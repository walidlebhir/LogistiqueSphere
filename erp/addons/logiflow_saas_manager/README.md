# logiflow_saas_manager — back-office LogiFlow (Odoo 19 Community)

Module Odoo de l'exploitant LogiFlow (spécification `12_exploitant_logiflow_admin_conformite.md`,
contrats de `15_systemes_externes.md`). Il pilote le cycle du transporteur et appelle l'API interne du
backend Spring Boot `logisphere`.

## Ce que fait le module

| Spécification | Dans Odoo |
|---|---|
| Inscription sur le site | Toutes les 5 min (ou bouton **Synchroniser les inscriptions** en haut de la liste des dossiers), les comptes transporteurs créés dans l'application Business (`GET /internal/tenants/pending`) deviennent des dossiers « En vérification », origine *Inscription sur le site*. **Renvoyer** envoie le refus et son motif à Spring (`reject`) ; quand le transporteur resoumet, le dossier revient en vérification. **Activer** valide le tenant existant (`approve`) au lieu d'en créer un |
| US-LFA-01 pipeline | Bouton **Dossier transporteur** sur une opportunité CRM → dossier `DRAFT` |
| US-LFA-02 devis / contrat | Plans (Starter, Pro, Enterprise), options premium, remise, essai ; **Contrat signé : confirmer** crée l'abonnement |
| US-LFA-03 conformité | 7 pièces (RC, ICE, licence, 2 assurances, RIB, pièce du représentant) : valider, refuser (motif), demander un complément, dates d'expiration ; **Approuver** → `APPROVED` (`CarrierApproved`) |
| US-LFA-04 expirations | Tâche quotidienne : activité avant échéance ; pièce critique expirée → blocage marketplace proposé, bouton **Bloquer sur la marketplace** |
| US-LFA-06 provisioning | **Activer** : `PROVISIONING` puis `POST /internal/tenants` avec `provisioningKey` (UUID conservé). Échec → reste `PROVISIONING`, bouton **Relancer** avec la même clé |
| US-LFA-07 droits | Toute modification d'un abonnement confirmé incrémente `entitlement_version` et envoie `PUT /internal/tenants/{id}/entitlements` |
| US-LFA-08 suspension | **Suspendre** (motif UNPAID / NON_COMPLIANCE / SANCTION / OTHER), **Réactiver**, **Clôturer** |
| US-LFA-11 consommation | **Lire la consommation** (`GET /internal/tenants/{id}/usage`) dans l'onglet LogiSphere |
| RG-LFA-03 | Le commercial d'un dossier ne peut pas en approuver la conformité |
| RG-TR-41 / US-LFA-07 CA2 | File d'intégration : appels envoyés dans l'ordre par dossier, relance toutes les 5 min avec délai croissant, abandon + activité après 8 échecs ou sur un refus 4xx |

Rôles (Paramètres > Utilisateurs, section *LogiFlow SaaS*) : **Commercial LogiFlow**, **Conformité**,
**Super administrateur** (inclut les deux autres ; donné à l'administrateur Odoo à l'installation).

Abonnements : Odoo Community n'a pas l'application *Subscriptions* (Enterprise). Le modèle
`logiflow.subscription` en reprend le nécessaire. Avec Enterprise, on pourra brancher `sale.order`
récurrent à la place et garder la même publication des droits.

## Installation (docker-compose de `erp/`)

1. Le dossier `erp/addons` est monté dans `/mnt/extra-addons` : le module y est déjà.
2. `docker compose up -d`, ouvrir http://localhost:8069, créer la base, puis **Applications** →
   mettre à jour la liste → installer **LogiFlow – Gestion SaaS des transporteurs**.
3. **LogiFlow > Configuration > Paramètres** :
   - URL du backend : `http://host.docker.internal:8081` (Spring Boot lancé sur la machine) ;
   - clé d'API interne : la même valeur que `INTERNAL_API_KEY` côté Spring Boot (32 caractères minimum).

## Parcours de test manuel

Inscription depuis le site : créer un compte transporteur dans l'application web, puis dans Odoo
**LogiFlow > Transporteurs > Dossiers > Synchroniser les inscriptions**. Le dossier apparaît « En vérification ».

Dossier créé dans Odoo :

1. CRM : créer une opportunité avec un email → **Dossier transporteur**.
2. Joindre les 7 pièces (avec date d'expiration pour licence, assurances et pièce d'identité) → **Soumettre**.
3. Avec un utilisateur *Conformité* différent du commercial : valider les pièces → **Approuver**.
4. **Abonnements** : créer un abonnement Pro pour ce dossier → **Contrat signé : confirmer**.
5. Super administrateur : **Activer** → le dossier passe `Actif`, le tenant apparaît dans l'onglet *LogiSphere*,
   les droits partent tout de suite (abonnement *Synchronisé*).

## Tests

```bash
odoo-bin -d <base> -i logiflow_saas_manager --test-tags=/logiflow_saas_manager --stop-after-init
```

16 tests (`tests/test_carrier_lifecycle.py`) ; le backend Spring Boot y est remplacé par un faux serveur
qui applique les mêmes règles d'idempotence.

## Réception des événements Spring Boot (Spring → Odoo)

Spring Boot écrit ses événements dans une outbox (même transaction que le changement métier) puis les envoie
à `POST /logiflow/api/v1/events` avec la clé partagée `X-LogiFlow-Api-Key` (la même que
`LOGIFLOW_INTERNAL_API_KEY`), `Idempotency-Key` et `X-Correlation-Id`.

| Événement | Effet dans Odoo |
|---|---|
| `TenantRegistered`, `TenantResubmitted` | dossier transporteur créé / remis « En vérification » |
| `PaymentCaptured`, `RefundCompleted`, `CommissionCalculated`, `SettlementReconciled` | LogiFlow > Abonnements > Mouvements financiers |
| `SupportTicketRequested` | LogiFlow > Support > Tickets (numéro `LF-TCK-…` renvoyé à Spring) ; chaque changement de statut est renvoyé à Spring |
| `PlanChangeRequested` | LogiFlow > Abonnements > Demandes de changement de formule + activité pour le commercial |

Idempotence : un `eventId` déjà traité renvoie le même résultat sans nouvel effet. Codes : 200 traité / doublon,
401 mauvaise clé, 422 contenu refusé (Spring passe l'événement DEAD et alerte), 500/409 réessayé par Spring.
Suivi : Configuration > Événements reçus de Spring Boot (bouton « Retraiter » pour un événement en erreur).

Côté Spring (`logisphere/.env`) : `ODOO_BASE_URL` (défaut `http://localhost:8069`) et, si Odoo contient
plusieurs bases, `ODOO_DATABASE=<nom de la base>`. Supervision : `GET /internal/odoo/outbox/stats`,
relance : `POST /internal/odoo/outbox/{id}/retry`.
