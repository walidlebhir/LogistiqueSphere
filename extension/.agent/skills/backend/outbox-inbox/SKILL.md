---
name: outbox-inbox
description: Implémenter les échanges fiables avec Odoo, le PSP et les partenaires dans logisphere — outbox transactionnelle avec backoff et DEAD, inbox idempotente, webhooks entrants signés, webhooks sortants, correlation_id. À utiliser dès qu'un changement métier doit être envoyé à un système externe ou qu'un message externe est reçu.
---

# Outbox, inbox et intégrations fiables

Références : RG-TR-37, 40, 41, 43, 44 (`00_regles_transverses.md`), `15_systemes_externes.md`,
migration `V22__odoointegration.sql` (tables `outbox_event`, `inbox_message`, `external_id_mapping`),
`V23__externalintegration.sql` (webhooks sortants), module `payment` (`PaymentWebhookReceipt`).

## Principes

- **Spring Boot n'écrit jamais dans la base Odoo** : uniquement par API (RG-TR-37).
- Un événement sortant est **écrit dans `outbox_event` dans la même transaction** que le changement métier (RG-TR-41).
  Un envoi réseau n'a jamais lieu dans la transaction métier.
- Chaque message entrant est **dédupliqué** par `(source, message_id)` dans `inbox_message` (RG-TR-40).
- Chaque échange porte le `correlation_id` de la requête d'origine (RG-TR-44).
- Indisponibilité d'Odoo : les opérations logistiques continuent ; les droits en cache restent valides jusqu'à `grace_until` (RG-TR-43).

## 1. Écrire dans l'outbox

Le module métier publie un événement interne ; le module `odoointegration` (qui dépend de lui) l'écoute
**de façon synchrone dans la même transaction** et écrit la ligne :

```java
// odoointegration/service/OutboxWriter.java
@Component
class OutboxWriter {
    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)   // même transaction que l'émetteur
    void on(TenantRegistered e) {
        outbox.save(OutboxEvent.pending("TENANT", e.tenantId(), "TenantRegistered", 1,
                json.write(e), clock.instant()));
    }
}
```

Règles de la ligne :
- `event_type` + `event_version` (contrat versionné ; ne jamais changer un payload sans incrémenter la version).
- `payload` JSONB **minimal** : identifiants, montants, statuts ; pas de données personnelles inutiles.
- `status = PENDING`, `attempts = 0`, `next_attempt_at = now`.

## 2. Relais d'envoi (publisher)

```java
@Scheduled(fixedDelayString = "${logisphere.outbox.poll:PT5S}")
void relay() {
    List<UUID> batch = tx.execute(s -> outbox.lockDue(clock.instant(), 50)); // FOR UPDATE SKIP LOCKED
    batch.forEach(this::sendOne);   // chaque envoi : appel HTTP HORS transaction, puis mise à jour dans une transaction courte
}
```

```sql
SELECT id FROM odoointegration.outbox_event
WHERE status IN ('PENDING','FAILED') AND next_attempt_at <= :now
ORDER BY created_at
LIMIT :n
FOR UPDATE SKIP LOCKED;
```

- Succès → `SENT`, `sent_at`.
- Échec → `attempts + 1`, `status = FAILED`, `next_attempt_at = now + min(2^attempts × 5 s, 1 h) + jitter`,
  `last_error` tronqué à 500 caractères (sans secret).
- Au-delà de N essais (ex. 10) → `DEAD` + alerte (métrique, audit) ; rejouable manuellement par un endpoint interne.
- Envoi **au moins une fois** : le destinataire doit être idempotent → envoyer l'`id` de l'outbox comme clé
  d'idempotence (en-tête `Idempotency-Key`) et le `correlation_id` (en-tête `X-Correlation-Id`).
- Plusieurs instances de l'application : `SKIP LOCKED` suffit ; pas besoin de verrou distribué.
- Ordre : garanti seulement par agrégat si on envoie dans l'ordre `created_at` et qu'on bloque l'agrégat tant qu'un
  événement plus ancien est `FAILED` (à faire si Odoo exige l'ordre, ex. versions d'entitlements).

## 3. Inbox (messages entrants Odoo / partenaires)

1. Authentifier (chaîne `/internal/**` avec `X-Internal-Api-Key`, comparaison en temps constant — déjà en place).
2. Dans **une** transaction : insérer `inbox_message(source, message_id, message_type, correlation_id, received_at)` ;
   si la contrainte `uq_inbox_source_message` existe déjà → renvoyer 200 avec le résultat précédent, **sans effet**.
3. Appliquer le changement métier via le service du module concerné, puis `processed_at = now`.
4. Messages à version (entitlements, synchro ticket) : ignorer une version **plus ancienne** que celle stockée.

## 4. Webhooks PSP

- Vérifier la **signature HMAC** du PSP sur le corps brut (avant désérialisation), horodatage < 5 min (anti-rejeu).
- Déduplication par `PaymentWebhookReceipt (provider, event_id)` UNIQUE.
- Répondre 2xx rapidement ; traitement métier dans la même transaction courte ou via inbox.
- Le PSP est la source de vérité de l'argent : en cas de doute, relire l'état chez le PSP (job de réconciliation).

## 5. Webhooks sortants vers les clients (externalintegration)

- URL **HTTPS obligatoire**, refuser IP privées / `localhost` (anti-SSRF), timeouts courts (connexion 2 s, lecture 5 s).
- Signer chaque envoi : `X-Logiflow-Signature: t=<ts>,v1=<HMAC-SHA256(secret, ts.body)>` ; seule une **référence**
  du secret est stockée en base, le secret lui-même dans un coffre / variable d'environnement.
- `webhook_delivery` = même logique de retry/backoff/DEAD que l'outbox.

## 6. correlation_id

- Filtre servlet : lire `X-Correlation-Id` (sinon générer un UUID), le mettre dans le MDC (`correlationId`) et dans la réponse.
- Le stocker sur `outbox_event`/`inbox_message` et le propager sur tous les appels sortants.

## Checklist

- [ ] Aucune requête HTTP sortante à l'intérieur d'une méthode `@Transactional` métier.
- [ ] Ligne d'outbox écrite dans la même transaction (test : rollback métier ⇒ aucune ligne d'outbox).
- [ ] Doublon entrant ⇒ une seule application de l'effet (test d'intégration avec le même `message_id` deux fois).
- [ ] Backoff, plafond, `DEAD` et relance manuelle testés avec une `Clock` fixe.
- [ ] Aucune donnée sensible ni secret dans `payload` ou `last_error`.
