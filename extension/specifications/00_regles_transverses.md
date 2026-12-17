# 00 — Règles transverses (tous acteurs)

Ces règles s'appliquent à toutes les spécifications par acteur. Elles constituent la base d'une **constitution** de projet en Spec-Driven Development.

## 1. Identité, comptes et contexte

| ID | Règle |
|---|---|
| RG-TR-01 | Un **compte utilisateur est global** (`app_user`) : la même personne peut être client et employé de un ou plusieurs transporteurs. |
| RG-TR-02 | Un employé agit toujours dans un **contexte de tenant explicite** (choisi à la connexion ou via un sélecteur). Toute requête Business porte ce contexte. |
| RG-TR-03 | Email unique, téléphone unique ; un compte non vérifié ne peut ni réserver ni payer. |
| RG-TR-04 | MFA **obligatoire** pour les rôles ADMIN, ACCOUNTANT et tous les rôles internes LogiFlow ; optionnelle pour les autres. |
| RG-TR-05 | Statuts de compte : `ACTIVE`, `LOCKED` (après 5 échecs de connexion, déblocage par délai ou réinitialisation), `DISABLED`. |
| RG-TR-06 | Langues : français (défaut), arabe (RTL), anglais. Les dates sont stockées en UTC et affichées dans le fuseau de l'utilisateur. |

## 2. Multi-tenant et autorisations

| ID | Règle |
|---|---|
| RG-TR-10 | Toute donnée privée d'un transporteur porte `tenant_id`. Isolation par filtre applicatif **et** RLS PostgreSQL. |
| RG-TR-11 | Données **publiques** : profil carrier publié, zones, offres publiées, avis approuvés. **Privées** : flotte, employés, chauffeurs, tarifs internes, clients propres, missions, incidents. **Partagées** : réservation, expédition, segment, accessibles uniquement aux parties autorisées (contrôle objet par objet). |
| RG-TR-12 | Un identifiant valide d'un autre tenant renvoie **404** (et non 403) pour ne pas révéler son existence. |
| RG-TR-13 | Le contrôle d'accès est **toujours côté serveur**. Masquer un bouton dans l'interface ne suffit pas. |
| RG-TR-14 | Un partenaire opérateur d'un segment ne voit que : adresses du segment, colis du segment, contact nécessaire, statut. Jamais le prix client ni la commission. |

## 3. Machines à états

Les transitions sont validées côté serveur. Toute transition non listée est refusée (`409 Conflict`).

### 3.1 Réservation (`booking.status`)

```mermaid
stateDiagram-v2
    [*] --> DRAFT
    DRAFT --> QUOTED : devis choisi
    QUOTED --> PENDING_PAYMENT : client valide
    QUOTED --> CANCELLED : abandon / devis expiré
    PENDING_PAYMENT --> PENDING_ACCEPTANCE : paiement autorisé (ou COD/compte B2B)
    PENDING_PAYMENT --> CANCELLED : échec définitif / délai dépassé
    PENDING_ACCEPTANCE --> CONFIRMED : transporteur accepte (manuel ou auto)
    PENDING_ACCEPTANCE --> REJECTED : refus motivé / SLA expiré
    PENDING_ACCEPTANCE --> CANCELLED : client annule
    CONFIRMED --> CANCELLED : annulation avant collecte (conditions)
    REJECTED --> [*]
    CANCELLED --> [*]
```

### 3.2 Expédition (`shipment.status`)

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> READY_FOR_PICKUP : étiquettes générées
    CREATED --> CANCELLED
    READY_FOR_PICKUP --> PICKED_UP : scan collecte / dépôt agence
    READY_FOR_PICKUP --> CANCELLED
    PICKED_UP --> IN_TRANSIT : scan chargement / hub
    IN_TRANSIT --> CUSTOMS_HOLD : retenue douane
    CUSTOMS_HOLD --> IN_TRANSIT : dédouané
    IN_TRANSIT --> OUT_FOR_DELIVERY : départ en tournée
    OUT_FOR_DELIVERY --> DELIVERED : POD valide
    OUT_FOR_DELIVERY --> DELIVERY_FAILED : échec motivé
    DELIVERY_FAILED --> OUT_FOR_DELIVERY : nouvelle tentative
    DELIVERY_FAILED --> RETURNING : retour décidé
    IN_TRANSIT --> RETURNING : refus / douane rejetée
    RETURNING --> RETURNED : remis à l'expéditeur
    PICKED_UP --> LOST : déclaré perdu
    IN_TRANSIT --> LOST
    CUSTOMS_HOLD --> LOST
    DELIVERED --> [*]
    RETURNED --> [*]
    LOST --> [*]
    CANCELLED --> [*]
```

| ID | Règle |
|---|---|
| RG-TR-20 | `DELIVERED`, `RETURNED`, `LOST`, `CANCELLED` sont **finaux** : un événement tardif (scan hors connexion rejoué) est enregistré dans l'historique mais **ne fait pas régresser** l'état. |
| RG-TR-21 | Les événements sont ordonnés par `occurred_at` (heure terrain) et non par `received_at`. |
| RG-TR-22 | L'état d'une expédition est l'agrégat de ses colis : `DELIVERED` quand tous les colis sont livrés ; livraison partielle signalée comme anomalie. |
| RG-TR-23 | `LOST` ne peut être déclaré que par un ADMIN/DISPATCHER après enquête (incident `LOSS` ouvert depuis ≥ 72 h, `[À CLARIFIER]` délai). |
| RG-TR-24 | La facturation n'est pas un statut de transport. |

### 3.3 Segment, mission, affectation

- Segment : `PLANNED → ASSIGNED → STARTED → HANDED_OVER → COMPLETED`, ou `FAILED`.
- Mission : `PLANNED → ASSIGNED → IN_PROGRESS → COMPLETED`, ou `FAILED` / `CANCELLED`.
- Affectation : `PROPOSED → ACCEPTED | DECLINED`, puis éventuellement `REVOKED`.

### 3.4 Paiement, règlement, ticket

- Paiement : `PENDING → AUTHORIZED → CAPTURED → PARTIALLY_REFUNDED → REFUNDED` ; `FAILED` ; `DISPUTED`.
- Règlement : `PENDING → ELIGIBLE → PROCESSING → PAID → RECONCILED` ; `ON_HOLD` (litige) ; `FAILED`.
- Ticket : `OPEN → IN_PROGRESS → WAITING_CUSTOMER → RESOLVED → CLOSED` ; `ESCALATED`.

## 4. Tarification et argent

| ID | Règle |
|---|---|
| RG-TR-30 | Montants en `NUMERIC(14,2)` / `BigDecimal`, toujours avec une devise ISO 4217. Arrondi bancaire (HALF_EVEN) à 2 décimales. |
| RG-TR-31 | **Prix = base + suppléments + options + taxes − remises.** |
| RG-TR-32 | Poids volumétrique = L × l × h (cm) / `volumetric_divisor` ; poids taxable = max(réel, volumétrique) si la grille le prévoit. |
| RG-TR-33 | Le **devis est figé** (snapshot JSONB) au moment de la réservation ; un changement ultérieur de grille n'affecte pas la réservation. |
| RG-TR-34 | Un devis expiré (`valid_until` dépassé) ne peut pas être réservé : nouveau devis obligatoire. |
| RG-TR-35 | La **commission est figée** (règle Odoo appliquée + taux) à la réservation ; recalculée en cas de remboursement. |
| RG-TR-36 | International : prix garanti séparé des droits et taxes estimés ; taux de change et date conservés. |
| RG-TR-37 | Odoo comptabilise et rapproche ; il ne remplace pas le PSP. Spring Boot n'écrit jamais dans la base Odoo. |

## 5. Fiabilité et intégrations

| ID | Règle |
|---|---|
| RG-TR-40 | Toute opération rejouable (webhook PSP, scan hors connexion, provisioning) porte une **clé d'idempotence** unique. Un doublon renvoie le résultat initial sans effet. |
| RG-TR-41 | Les événements sortants passent par l'**outbox transactionnelle** (écrits dans la même transaction que le changement métier), avec retries à backoff exponentiel puis DLQ (`DEAD`). |
| RG-TR-42 | Verrou optimiste (`version`) sur `booking`, `shipment`, `mission`, `vehicle` : une modification concurrente renvoie `409` et l'utilisateur recharge. |
| RG-TR-43 | Une indisponibilité d'Odoo n'interrompt pas les opérations logistiques déjà autorisées : les droits en cache restent valides jusqu'à `grace_until`. |
| RG-TR-44 | Chaque requête porte un `correlation_id` propagé vers Odoo, PSP et partenaires. |

## 6. Abonnement et quotas

| ID | Règle |
|---|---|
| RG-TR-50 | Les quotas (`USERS`, `VEHICLES`, `SHIPMENTS`, `API_CALLS`, `AI_TOKENS`) sont contrôlés **côté serveur** avant création. Quota atteint → `402`/`403` avec message explicite et lien vers la demande de changement d'offre. |
| RG-TR-51 | Statut `PAST_DUE` : fonctionnement normal jusqu'à `grace_until`, bannière d'avertissement. `SUSPENDED` : plus de nouvelles réservations ni de nouveaux utilisateurs ; les expéditions en cours continuent. |
| RG-TR-52 | Les fonctionnalités (ex. `international`, `api_access`, `route_optimization`, `ai_assistant`) sont activées par `subscription_entitlement.features`. |

## 7. Audit, données personnelles, documents

| ID | Règle |
|---|---|
| RG-TR-60 | Actions sensibles journalisées dans `audit_event` : connexion, changement de rôle, modification de tarif, acceptation/refus, annulation, remboursement, affectation, POD, export, accès support. |
| RG-TR-61 | GPS collecté **uniquement pendant une mission active**, à une fréquence configurable, avec information du chauffeur. |
| RG-TR-62 | Documents (étiquettes, POD, pièces douane, justificatifs) en stockage objet privé ; accès par **liens temporaires** signés (15 min par défaut). Types de fichiers contrôlés et analysés. |
| RG-TR-63 | Minimisation : le chauffeur voit nom, téléphone et adresse du destinataire **uniquement pendant la mission** ; masqués ensuite. |
| RG-TR-64 | Durées de conservation configurables ; export et suppression des données personnelles sur demande, sauf obligation légale (pièces comptables). |

## 8. Notifications

Canaux : email, SMS, push, in-app, selon préférences de l'utilisateur. Les notifications transactionnelles (confirmation, livraison, OTP) ne peuvent pas être désactivées ; les communications marketing exigent `marketing_consent`.

| Événement | Destinataires |
|---|---|
| BookingConfirmed / Rejected | Client |
| Nouvelle demande | Commercial / admin transporteur |
| PICKED_UP, OUT_FOR_DELIVERY, DELIVERED | Client, destinataire |
| DELIVERY_FAILED, retard ETA > seuil | Client, destinataire, dispatcher |
| Nouvelle mission / modification / annulation | Chauffeur |
| Incident ouvert / escaladé | Dispatcher, admin |
| Document flotte expirant (J-30, J-7) | Responsable flotte |
| Quota à 80 % / 100 % | Admin transporteur |
| Règlement payé | Comptable transporteur |
