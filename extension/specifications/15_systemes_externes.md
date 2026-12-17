# 15 — Systèmes externes (acteurs non humains)

Les systèmes ci-dessous sont des **acteurs** au sens des cas d'utilisation : ils déclenchent ou reçoivent des actions. Chacun a un compte de service, une authentification propre et des contrats versionnés.

| Système | Rôle | Sens | Authentification |
|---|---|---|---|
| Odoo (LogiFlow) | Back-office commercial et comptable | ↔ | OAuth2 client credentials / mTLS |
| PSP (prestataire de paiement) | Encaissements, remboursements, versements | ↔ | Clé API + webhooks signés |
| Assistant IA (FastAPI / LangGraph) | Agents conversationnels | → Spring Boot | Jeton de service + jeton utilisateur délégué |
| Plateformes e-commerce / ERP clients | Création d'expéditions, retour du suivi | ↔ | Clés API client, webhooks signés |
| Systèmes de partenaires transport | Statuts de segments | ↔ | Clés API partenaire, webhooks signés |
| Fournisseurs SMS / email / push | Notifications | ← | Clé API |
| Stockage objet | Documents, photos, étiquettes | ← | Identifiants serveur, URL signées |

---

## 1. Odoo

### Appels Odoo → Spring Boot

| Opération | Effet | Idempotence |
|---|---|---|
| `POST /internal/tenants` | Crée tenant + carrier + invitation admin | `provisioning_key` |
| `PUT /internal/tenants/{id}/entitlements` | Remplace les droits (plan, features, quotas, dates) | `entitlement_version` croissante |
| `POST /internal/tenants/{id}/suspend` / `activate` | Change le statut du tenant | État cible (rejouable) |
| `GET /internal/tenants/{id}/usage` | Consommation vs quotas | Lecture |
| `GET /internal/analytics` | Agrégats (volumes, GMV, qualité) | Lecture |

### Appels Spring Boot → Odoo (via outbox)

Création/consultation de tickets, demande de changement d'offre, consultation de factures, transmission des transactions et commissions.

**US-SYS-01** — Étant donné un provisioning déjà réussi, quand Odoo rappelle avec la même `provisioning_key`, alors Spring Boot renvoie `200` avec le même `tenant_id` sans rien créer.
**US-SYS-02** — Étant donné des droits version 5, quand Odoo envoie la version 4, alors elle est ignorée et journalisée.
**US-SYS-03** — Étant donné Odoo indisponible, quand un événement `CommissionCalculated` est émis, alors il reste `PENDING` dans l'outbox et est retenté avec backoff ; après N échecs il passe `DEAD` et une alerte est levée.

## 2. PSP

| Webhook | Effet backend |
|---|---|
| `payment.authorized` | `payment AUTHORIZED`, booking → `PENDING_ACCEPTANCE` |
| `payment.captured` | `payment CAPTURED`, `PaymentCaptured` |
| `payment.failed` | `payment FAILED`, nouvelle tentative possible |
| `refund.completed` | `refund COMPLETED`, paiement `PARTIALLY_REFUNDED`/`REFUNDED`, commission recalculée |
| `dispute.opened` / `closed` | `payment DISPUTED`, règlement `ON_HOLD` / libéré |
| `payout.paid` / `failed` | `settlement PAID` / `FAILED` |

**US-SYS-04** — Un webhook avec signature invalide est rejeté (`401`) et journalisé.
**US-SYS-05** — Un webhook reçu deux fois (même `psp_reference` + type) ne produit qu'un seul effet.
**US-SYS-06** — Un webhook arrivant avant l'objet local (course) est mis en attente et retraité.
**US-SYS-07** — Une autorisation non capturée est annulée si la réservation est refusée/annulée ; une autorisation proche de l'expiration déclenche une alerte.

## 3. Assistant IA

| Agent | Outils autorisés (API Spring Boot) | Actions nécessitant confirmation |
|---|---|---|
| Recommandation | Recherche d'offres, devis | Réservation |
| Tracking | Lecture des événements autorisés de l'utilisateur | — |
| Support | FAQ (RAG), création/suivi de ticket | Création de ticket |
| Abonnement | Plan, quotas, factures du tenant | Demande de changement d'offre |
| Dispatch | Proposition d'affectation/tournée (moteur déterministe) | Toute affectation |
| Douane | Aide code HS et documents | Validation de la déclaration |
| Analytics | Indicateurs autorisés | — |

**Règles :**
- RG-SYS-01 : l'IA agit **avec les droits de l'utilisateur** (jeton délégué), jamais avec un accès libre à la base.
- RG-SYS-02 : annulation, modification financière, affectation sensible ou action irréversible → confirmation explicite dans l'interface.
- RG-SYS-03 : appels d'outils journalisés ; documents externes traités comme non fiables ; données personnelles masquées dans les journaux.
- RG-SYS-04 : consommation de jetons comptée dans `usage_counter (AI_TOKENS)` ; quota bloquant.
- RG-SYS-05 : transfert vers un humain toujours possible.

## 4. E-commerce et partenaires

- API REST versionnée (`/api/v1`), en-tête `Idempotency-Key` obligatoire sur les créations.
- Webhooks sortants signés HMAC-SHA256 avec horodatage, retries 24 h, journal rejouable.
- Limitation de débit par clé ; quota `API_CALLS`.

## 5. Notifications

- Envoi asynchrone (file) ; échec d'un canal → canal de secours (SMS si push échoue) pour les messages critiques (OTP, livraison).
- Modèles traduits FR/AR/EN.

## 6. Questions ouvertes

- `[À CLARIFIER]` Version d'Odoo et API utilisée (JSON-RPC, REST).
- `[À CLARIFIER]` PSP et fournisseur SMS au Maroc.
