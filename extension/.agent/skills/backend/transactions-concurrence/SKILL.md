---
name: transactions-concurrence
description: Bien gérer les transactions et la concurrence dans logisphere — @Transactional (propagation, readOnly, rollback), verrou optimiste @Version, verrou pessimiste, UPDATE conditionnel, idempotence, événements après commit, retry. À utiliser pour toute méthode de service qui écrit en base, toute opération rejouable (webhook, scan, provisioning) ou tout conflit 409.
---

# Transactions, concurrence et idempotence

Références : `00_regles_transverses.md` RG-TR-40/41/42, `ARCHITECTURE.md` §1 et §7, `ApiExceptionHandler`
(`ObjectOptimisticLockingFailureException` et `DataIntegrityViolationException` → 409).

## 1. Frontières de transaction

| Règle | Détail |
|---|---|
| La transaction est ouverte **dans le service**, jamais dans le contrôleur ni le repository. | `@Transactional` sur la classe en `readOnly = true`, et `@Transactional` explicite sur chaque méthode d'écriture. |
| Une requête HTTP = une transaction métier. | `spring.jpa.open-in-view: false` (déjà configuré) : charger tout ce qu'il faut dans le service, mapper en DTO avant de sortir. |
| **Aucun appel réseau** (PSP, Odoo, email, S3) dans une transaction. | Écrire une ligne d'outbox (skill `outbox-inbox`) ou publier un événement traité après commit. |
| Rollback : par défaut seulement sur `RuntimeException`. | Toutes les exceptions métier (`DomainException`, `ConflictException`…) sont unchecked : garder ce choix. Une exception checked doit être convertie ou `rollbackFor` déclaré. |
| Pas d'auto-invocation. | `this.autreMethode()` ignore `@Transactional` (proxy). Mettre la méthode dans un autre bean ou réorganiser. |
| Méthodes `public` uniquement. | Les annotations sur méthodes privées sont ignorées. |

### Propagation — quand utiliser quoi

- `REQUIRED` (défaut) : cas normal ; un service d'un autre module appelé de façon synchrone rejoint la transaction.
- `REQUIRES_NEW` : uniquement pour ce qui doit être **conservé même si l'appelant échoue** (journal d'échec de connexion,
  compteur de tentatives, `audit_event` d'une tentative refusée). Attention : nouvelle connexion du pool (taille 10) → pas en boucle.
- `MANDATORY` : méthodes internes qui ne doivent jamais être appelées hors transaction (ex. écriture d'outbox).
- `NOT_SUPPORTED` : traitement long sans base (génération PDF) appelé depuis un service transactionnel.
- `@ApplicationModuleListener` = `@Async` + `@TransactionalEventListener(AFTER_COMMIT)` + `@Transactional(REQUIRES_NEW)` :
  l'écouteur ne voit que des données **commitées** et ne peut pas annuler l'émetteur.

### Isolation

`READ COMMITTED` (défaut PostgreSQL) suffit si on applique les verrous ci-dessous. Ne pas monter en `SERIALIZABLE`
sans gérer les erreurs `40001` par retry.

## 2. Choisir le bon mécanisme de concurrence

| Situation | Mécanisme | Exemple logisphere |
|---|---|---|
| Un utilisateur modifie un agrégat que d'autres peuvent modifier | **Verrou optimiste** `@Version Long version` | booking, shipment, mission, vehicle, payment, settlement, tenant (RG-TR-42) |
| Compteur / quota / stock | **UPDATE conditionnel atomique** | `UPDATE usage_counter SET used = used + 1 WHERE tenant_id=? AND metric=? AND used < quota` → 0 ligne = quota atteint (402/403, RG-TR-50) |
| Invariant « un seul actif » | **Index unique partiel** | `uq_assignment_active_per_mission ... WHERE status IN ('PROPOSED','ACCEPTED')` |
| Section critique courte entre plusieurs lignes (affectation chauffeur + véhicule) | **Verrou pessimiste** `@Lock(PESSIMISTIC_WRITE)` + `jakarta.persistence.lock.timeout` | `SELECT ... FOR UPDATE` sur driver puis vehicle, **toujours dans le même ordre** (évite les deadlocks) |
| Traitement par lot concurrent (outbox, relances) | `FOR UPDATE SKIP LOCKED` | Sélection des événements d'outbox dus |

### Verrou optimiste

```java
@Version
@Column(name = "version", nullable = false)
private Long version;          // BIGINT NOT NULL dans la migration
```

- Le client envoie la version lue (`If-Match: "3"` ou champ `version` dans le DTO) ; le service compare
  avant modification et lève `ConflictException` si elle diffère → 409, l'interface recharge (RG-TR-42).
- Pour une action **système** (écouteur, job), on peut réessayer : retry **à l'extérieur** de la transaction
  (le retry doit relancer une nouvelle transaction, jamais réessayer dans la même). Spring Framework 7 fournit
  `@Retryable` (`org.springframework.resilience.annotation`, activé par `@EnableResilientMethods`) — vérifier l'API
  dans la version exacte ; 3 essais, backoff court, seulement sur `ObjectOptimisticLockingFailureException`.
- Jamais de retry automatique pour une action **humaine** : l'utilisateur doit voir l'état à jour.

## 3. Idempotence (RG-TR-40)

Toute opération rejouable porte une clé unique et un doublon **renvoie le résultat initial sans effet**.

| Opération | Clé | Contrainte |
|---|---|---|
| Création de réservation | en-tête `Idempotency-Key` (client) | `uq_booking_customer_idempotency (customer_id, idempotency_key)` |
| Scan / événement de suivi hors connexion | `idempotency_key` généré par l'app chauffeur | `tracking_event.idempotency_key` UNIQUE |
| Webhook PSP | id d'événement du PSP | `payment_webhook_receipt` UNIQUE (provider, event_id) |
| Message Odoo entrant | `(source, message_id)` | `inbox_message` UNIQUE |
| Provisioning tenant | `provisioning_key` | UNIQUE |
| Notification | `deduplication_key` | UNIQUE |

Algorithme recommandé :

1. Chercher l'existant par clé → s'il existe, vérifier que la requête est **la même** (même client, même empreinte
   du corps) puis renvoyer sa vue (HTTP 200 au lieu de 201). Requête différente avec même clé → 422.
2. Sinon insérer. En cas de course, la contrainte UNIQUE gagne. **Attention PostgreSQL** : après une violation, la
   transaction est **annulée** ; on ne peut pas relire dans la même transaction. Deux options :
   - `INSERT ... ON CONFLICT DO NOTHING RETURNING id` (requête native) puis relire si rien n'est renvoyé ;
   - ou attraper `DataIntegrityViolationException` **dans l'appelant**, hors de la transaction, puis relire dans une nouvelle.
3. La clé est stockée sur la ligne métier elle-même (même transaction) : pas de table de clés séparée à synchroniser.

## 4. Événements et cohérence

- Publication : `ApplicationEventPublisher.publishEvent(dto)` **dans** la transaction de l'émetteur.
- Limite actuelle (ARCHITECTURE §7) : pas de registre de publication → événement perdu si l'appli s'arrête entre
  commit et écouteur. Correctif : ajouter `spring-modulith-starter-jpa`, créer la table `event_publication` par
  migration Flyway (copier le DDL `schema-postgresql.sql` fourni dans le jar de **la version exacte** de Spring Modulith),
  activer `spring.modulith.events.republish-outstanding-events-on-restart=true`.
- Événements vers l'extérieur (Odoo, PSP, webhooks clients) : **outbox**, skill `outbox-inbox`.
- Écouteurs idempotents : un même événement rejoué ne crée rien en double (vérifier l'existence ou contrainte UNIQUE).

## 5. Étapes pour une nouvelle méthode d'écriture

1. Identifier l'agrégat modifié et sa règle de concurrence (tableau §2).
2. `@Transactional` sur la méthode publique du service ; aucune I/O externe à l'intérieur.
3. Vérifier accès (tenant + rôle) **avant** de charger les données.
4. Charger avec filtre tenant (et `version` attendue si fournie) ; appeler la méthode métier de l'entité.
5. Si opération rejouable : clé d'idempotence + contrainte UNIQUE + chemin « doublon ».
6. Publier les événements ; écrire l'outbox si un système externe doit être informé.
7. Tests : conflit de version → 409 ; doublon → même résultat, une seule ligne ; deux threads concurrents
   (Testcontainers, `CountDownLatch`) → un seul gagnant pour les invariants (affectation, quota).

## Pièges fréquents

- `@Transactional` sur un contrôleur ou sur une méthode privée/auto-invoquée.
- `findById` puis `save` d'un objet construit à la main (écrase la version) : toujours modifier l'entité chargée.
- Lire un quota, puis l'incrémenter en deux requêtes (course) → utiliser l'UPDATE conditionnel.
- Appeler le PSP puis enregistrer : si le commit échoue, l'argent est pris sans trace → outbox / statut `PENDING` d'abord.
- `REQUIRES_NEW` dans une boucle → épuisement du pool Hikari (10 connexions).
