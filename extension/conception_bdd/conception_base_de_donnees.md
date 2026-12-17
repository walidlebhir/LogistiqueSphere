# LogiFlow — Conception de la base de données (backend Spring Boot)

**Source :** `LogiFlow_Specifications_Fonctionnelles.md` (sections 8, 11 et 12)
**SGBD :** PostgreSQL + PostGIS (base du backend Spring Boot)
**Hors périmètre :** la base Odoo. Elle reste séparée ; Spring Boot ne garde que les identifiants Odoo (`odoo_ref`).

## 1. Principes de conception

| Règle | Application dans le schéma |
|---|---|
| Identifiants | Clé primaire `id UUID` partout. Les références lisibles (réservation, suivi, colis) ont leur propre colonne unique. |
| Multi-tenant | Toute donnée privée d'un transporteur porte `tenant_id` (FK `tenant`). Isolation par filtre applicatif + RLS PostgreSQL. |
| Données partagées | `booking`, `shipment`, `transport_leg` sont visibles par plusieurs parties : contrôle d'accès au niveau objet. |
| Montants | `NUMERIC(14,2)` + colonne `currency CHAR(3)` (ISO 4217). Jamais de `float`. |
| Dates | `TIMESTAMPTZ` stocké en UTC. |
| Géographie | `GEOGRAPHY(Point,4326)` pour les positions, `GEOGRAPHY(MultiPolygon,4326)` pour les zones, index GiST. |
| Snapshots | Devis et commission copiés en `JSONB` au moment de la réservation (le tarif peut changer ensuite). |
| Idempotence | `idempotency_key` unique sur les événements rejouables (scans hors connexion, webhooks PSP, provisioning). |
| Audit | Colonnes `created_at`, `updated_at`, `created_by` sur les tables métier + table `audit_event`. |
| Verrou optimiste | Colonne `version INTEGER` (JPA `@Version`) sur les tables à forte concurrence : `booking`, `shipment`, `mission`, `vehicle`. |

## 2. Découpage par module

| Module (spéc. §10) | Tables |
|---|---|
| identity | `app_user` |
| customer | `customer`, `customer_organization`, `address` |
| tenant / carrier | `tenant`, `carrier`, `employee`, `agency`, `hub` |
| fleet / driver | `vehicle`, `driver` |
| marketplace / pricing | `coverage_zone`, `service_offer`, `rate_card`, `quote` |
| booking / shipment / parcel | `booking`, `shipment`, `parcel` |
| transport-leg / dispatch | `transport_leg`, `mission`, `mission_parcel`, `driver_assignment` |
| tracking | `tracking_event`, `proof_of_delivery`, `incident` |
| customs | `customs_document` |
| payment / commission / settlement | `payment`, `refund`, `commission`, `settlement`, `settlement_line` |
| review / support | `review`, `support_ticket_reference` |
| subscription | `subscription_entitlement`, `usage_counter` |
| transverse | `audit_event`, `outbox_event` |

## 3. Tables

Légende : **PK** clé primaire, **FK** clé étrangère, **UQ** unique, **NN** non nul.

### 3.1 Identité et clients

**app_user** — compte global (client ou employé transporteur)

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| email | VARCHAR(255) | UQ, NN |
| phone | VARCHAR(30) | UQ |
| password_hash | VARCHAR(255) | NN |
| first_name / last_name | VARCHAR(100) | |
| locale | VARCHAR(10) | défaut `fr` (fr, ar, en) |
| mfa_enabled | BOOLEAN | défaut false |
| email_verified_at / phone_verified_at | TIMESTAMPTZ | |
| status | VARCHAR(20) | ACTIVE, LOCKED, DISABLED |
| created_at / updated_at | TIMESTAMPTZ | NN |

**customer_organization** — client professionnel (B2B)

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| legal_name | VARCHAR(200) | NN |
| tax_id (ICE / TVA) | VARCHAR(50) | |
| billing_email | VARCHAR(255) | |
| billing_address_id | UUID | FK `address` |
| created_at | TIMESTAMPTZ | NN |

**customer** — profil client marketplace

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| user_id | UUID | FK `app_user`, UQ, NN |
| type | VARCHAR(20) | INDIVIDUAL, BUSINESS |
| organization_id | UUID | FK `customer_organization`, nul si particulier |
| org_role | VARCHAR(20) | OWNER, MEMBER (si B2B) |
| marketing_consent | BOOLEAN | défaut false |
| created_at | TIMESTAMPTZ | NN |

**address** — adresses (favorites, expéditeur, destinataire, sites)

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| customer_id | UUID | FK `customer`, nul si adresse de site transporteur |
| tenant_id | UUID | FK `tenant`, nul si adresse client |
| label | VARCHAR(100) | ex. « Maison », « Entrepôt » |
| contact_name / contact_phone | VARCHAR | |
| line1 / line2 | VARCHAR(255) | |
| city / region / postal_code | VARCHAR | |
| country_code | CHAR(2) | NN (ISO 3166) |
| location | GEOGRAPHY(Point) | index GiST |
| is_favorite | BOOLEAN | |

### 3.2 Tenants et transporteurs

**tenant** — espace SaaS d'un transporteur (provisionné par Odoo)

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| odoo_ref | VARCHAR(50) | UQ, NN |
| name | VARCHAR(200) | NN |
| status | VARCHAR(20) | DRAFT, UNDER_REVIEW, APPROVED, PROVISIONING, ACTIVE, SUSPENDED, CLOSED |
| provisioning_key | VARCHAR(100) | UQ (idempotence du POST /internal/tenants) |
| activated_at / suspended_at / closed_at | TIMESTAMPTZ | |
| created_at | TIMESTAMPTZ | NN |

**carrier** — profil public marketplace du transporteur (1-1 avec tenant)

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| tenant_id | UUID | FK `tenant`, UQ, NN |
| legal_name / display_name | VARCHAR(200) | NN |
| logo_url / description | TEXT | |
| public_email / public_phone | VARCHAR | |
| opening_hours | JSONB | |
| terms | TEXT | conditions générales |
| rating_avg | NUMERIC(3,2) | calculé depuis `review` |
| marketplace_status | VARCHAR(20) | HIDDEN, PENDING_VALIDATION, PUBLISHED, BLOCKED |

**agency** et **hub** — sites physiques du transporteur

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| tenant_id | UUID | FK `tenant`, NN |
| name / code | VARCHAR | UQ (tenant_id, code) |
| address_id | UUID | FK `address` |
| is_relay_point (agency) / capacity_m3 (hub) | BOOLEAN / NUMERIC | |
| status | VARCHAR(20) | ACTIVE, CLOSED |

**employee** — appartenance d'un utilisateur à un tenant (un utilisateur peut appartenir à plusieurs tenants)

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| tenant_id | UUID | FK `tenant`, NN |
| user_id | UUID | FK `app_user`, NN, UQ (tenant_id, user_id) |
| agency_id | UUID | FK `agency` (périmètre) |
| role | VARCHAR(30) | ADMIN, SALES, DISPATCHER, AGENT, ACCOUNTANT, FLEET_MANAGER, DRIVER |
| status | VARCHAR(20) | INVITED, ACTIVE, DISABLED |
| invited_at / joined_at | TIMESTAMPTZ | |

### 3.3 Flotte et chauffeurs

**vehicle**

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| tenant_id | UUID | FK `tenant`, NN |
| agency_id | UUID | FK `agency` |
| plate_number | VARCHAR(20) | UQ (tenant_id, plate_number) |
| type | VARCHAR(20) | MOTORBIKE, VAN, TRUCK, SEMI_TRAILER |
| max_weight_kg / max_volume_m3 | NUMERIC(10,2) | NN |
| insurance_expiry / inspection_expiry | DATE | alertes documentaires |
| status | VARCHAR(20) | AVAILABLE, IN_USE, MAINTENANCE, OUT_OF_SERVICE |
| version | INTEGER | verrou optimiste |

**driver**

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| tenant_id | UUID | FK `tenant`, NN |
| employee_id | UUID | FK `employee`, UQ, NN |
| license_number / license_category | VARCHAR | |
| license_expiry | DATE | |
| current_vehicle_id | UUID | FK `vehicle` |
| availability | VARCHAR(20) | OFF_DUTY, AVAILABLE, ON_MISSION |
| skills | JSONB | ex. fragile, ADR, frigorifique |

### 3.4 Offres et tarification

**coverage_zone**

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| tenant_id | UUID | FK `tenant`, NN |
| name | VARCHAR(100) | |
| country_code | CHAR(2) | NN |
| region / city | VARCHAR | |
| postal_codes | TEXT[] | |
| area | GEOGRAPHY(MultiPolygon) | index GiST |
| excluded | BOOLEAN | zone exclue |

**service_offer**

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| tenant_id | UUID | FK `tenant`, NN |
| carrier_id | UUID | FK `carrier`, NN |
| name | VARCHAR(150) | NN |
| service_type | VARCHAR(20) | EXPRESS, STANDARD, PICKUP, RELAY, FREIGHT, SPECIALIZED |
| transport_mode | VARCHAR(10) | ROAD, AIR, SEA |
| scope | VARCHAR(15) | NATIONAL, INTERNATIONAL |
| max_weight_kg / max_length_cm | NUMERIC | |
| home_pickup / relay_dropoff / cod_allowed | BOOLEAN | |
| estimated_days_min / max | SMALLINT | |
| status | VARCHAR(20) | DRAFT, PENDING_VALIDATION, PUBLISHED, SUSPENDED |

**rate_card** — grille tarifaire versionnée

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| tenant_id | UUID | FK `tenant`, NN |
| service_offer_id | UUID | FK `service_offer`, NN |
| origin_zone_id / destination_zone_id | UUID | FK `coverage_zone` |
| weight_from_kg / weight_to_kg | NUMERIC(10,3) | |
| currency | CHAR(3) | NN |
| base_price / price_per_kg / minimum_price | NUMERIC(14,2) | |
| volumetric_divisor | INTEGER | ex. 5000 (poids taxable) |
| surcharges | JSONB | carburant, zone éloignée, fragile… |
| valid_from / valid_to | DATE | dates d'effet |

**quote** — devis versionné, à durée de validité

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| customer_id | UUID | FK `customer` |
| tenant_id | UUID | FK `tenant`, NN |
| service_offer_id / rate_card_id | UUID | FK |
| origin_address_id / destination_address_id | UUID | FK `address` |
| quote_version | INTEGER | NN |
| real_weight_kg / volumetric_weight_kg / chargeable_weight_kg | NUMERIC(10,3) | |
| base_amount / surcharges_amount / options_amount / tax_amount / discount_amount / total_amount | NUMERIC(14,2) | total = base + suppléments + options + taxes − remises |
| estimated_duties | NUMERIC(14,2) | international, séparé du prix garanti |
| currency | CHAR(3) | NN |
| exchange_rate / exchange_rate_date | NUMERIC(18,8) / DATE | |
| valid_until | TIMESTAMPTZ | NN |
| is_manual | BOOLEAN | devis manuel fret complexe |
| pricing_snapshot | JSONB | détail du calcul |

### 3.5 Réservation, expédition, colis

**booking** — réservation (marketplace ou commande directe)

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| reference | VARCHAR(20) | UQ, NN |
| channel | VARCHAR(15) | MARKETPLACE, DIRECT, API |
| customer_id | UUID | FK `customer`, NN |
| tenant_id | UUID | FK `tenant`, NN (transporteur) |
| quote_id | UUID | FK `quote`, UQ |
| sender_address_id / recipient_address_id | UUID | FK `address`, NN |
| pickup_mode | VARCHAR(15) | HOME_PICKUP, AGENCY_DROPOFF, RELAY_DROPOFF |
| pickup_slot_start / pickup_slot_end | TIMESTAMPTZ | |
| instructions | TEXT | |
| total_amount | NUMERIC(14,2) | |
| currency | CHAR(3) | |
| quote_snapshot / commission_snapshot | JSONB | figés à la réservation |
| status | VARCHAR(20) | DRAFT, QUOTED, PENDING_PAYMENT, PENDING_ACCEPTANCE, CONFIRMED, REJECTED, CANCELLED |
| rejection_reason | TEXT | |
| version | INTEGER | |
| created_at / confirmed_at / cancelled_at | TIMESTAMPTZ | |

**shipment** — expédition (une réservation contient 1..n expéditions)

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| booking_id | UUID | FK `booking`, NN |
| tenant_id | UUID | FK `tenant`, NN |
| tracking_number | VARCHAR(30) | UQ, NN |
| guest_tracking_token | VARCHAR(64) | UQ (lien destinataire invité) |
| origin_address_id / destination_address_id | UUID | FK `address` |
| is_international | BOOLEAN | |
| cod_amount | NUMERIC(14,2) | paiement à la livraison |
| status | VARCHAR(20) | CREATED, READY_FOR_PICKUP, PICKED_UP, IN_TRANSIT, CUSTOMS_HOLD, OUT_FOR_DELIVERY, DELIVERED, DELIVERY_FAILED, RETURNING, RETURNED, LOST, CANCELLED |
| return_of_shipment_id | UUID | FK `shipment` (expédition inverse) |
| estimated_delivery_at / delivered_at | TIMESTAMPTZ | |
| version | INTEGER | |

**parcel** — colis (référence unique par colis)

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| shipment_id | UUID | FK `shipment`, NN |
| barcode | VARCHAR(40) | UQ, NN (QR / code-barres) |
| weight_kg | NUMERIC(10,3) | NN |
| length_cm / width_cm / height_cm | NUMERIC(8,2) | |
| content_description | VARCHAR(255) | |
| declared_value | NUMERIC(14,2) | |
| currency | CHAR(3) | |
| is_fragile / is_regulated | BOOLEAN | |
| status | VARCHAR(20) | même cycle que l'expédition, au niveau colis |

### 3.6 Segments, missions et dispatch

**transport_leg** — segment de transport (chaque segment a un opérateur)

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| shipment_id | UUID | FK `shipment`, NN |
| sequence | SMALLINT | UQ (shipment_id, sequence) |
| operator_tenant_id | UUID | FK `tenant`, NN (transporteur ou partenaire) |
| transport_mode | VARCHAR(10) | ROAD, AIR, SEA |
| from_hub_id / to_hub_id | UUID | FK `hub` (ou adresses) |
| from_address_id / to_address_id | UUID | FK `address` |
| planned_departure / planned_arrival | TIMESTAMPTZ | |
| actual_departure / actual_arrival | TIMESTAMPTZ | |
| status | VARCHAR(15) | PLANNED, ASSIGNED, STARTED, HANDED_OVER, COMPLETED, FAILED |
| handover_proof_url | TEXT | preuve de transfert |

**mission** — travail opérationnel (collecte, transfert, livraison)

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| tenant_id | UUID | FK `tenant`, NN |
| transport_leg_id | UUID | FK `transport_leg` |
| type | VARCHAR(15) | PICKUP, TRANSFER, DELIVERY, RETURN |
| scheduled_date | DATE | NN |
| route_order | SMALLINT | ordre dans la tournée |
| status | VARCHAR(15) | PLANNED, ASSIGNED, IN_PROGRESS, COMPLETED, FAILED, CANCELLED |
| failure_reason | VARCHAR(50) | motif normalisé |
| version | INTEGER | |

**mission_parcel** — colis traités par une mission (N-N)

| Colonne | Type | Contraintes |
|---|---|---|
| mission_id | UUID | PK, FK `mission` |
| parcel_id | UUID | PK, FK `parcel` |
| scanned_at | TIMESTAMPTZ | |

**driver_assignment** — affectation chauffeur + véhicule à une mission

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| mission_id | UUID | FK `mission`, NN |
| driver_id | UUID | FK `driver`, NN |
| vehicle_id | UUID | FK `vehicle` |
| assigned_by | UUID | FK `employee` |
| assigned_at | TIMESTAMPTZ | NN |
| status | VARCHAR(15) | PROPOSED, ACCEPTED, DECLINED, REVOKED |

Contrainte métier : pas deux affectations actives du même chauffeur ou véhicule sur des missions qui se chevauchent (vérification applicative + index partiel).

### 3.7 Suivi, preuves, incidents, douane

**tracking_event**

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| shipment_id | UUID | FK `shipment`, NN |
| parcel_id / transport_leg_id / mission_id | UUID | FK (optionnels) |
| event_type | VARCHAR(30) | SCAN_PICKUP, SCAN_LOAD, SCAN_UNLOAD, HANDOVER, OUT_FOR_DELIVERY, DELIVERED, FAILED, GPS_POSITION… |
| occurred_at | TIMESTAMPTZ | NN (heure du terrain) |
| received_at | TIMESTAMPTZ | NN (heure serveur) |
| location | GEOGRAPHY(Point) | |
| actor_employee_id | UUID | FK `employee` |
| source | VARCHAR(15) | DRIVER_APP, HUB_SCAN, PARTNER_API, SYSTEM |
| idempotency_key | VARCHAR(100) | UQ (scans hors connexion rejoués) |
| payload | JSONB | |

Index : (shipment_id, occurred_at). Les positions GPS haute fréquence peuvent aller dans une table partitionnée par mois.

**proof_of_delivery**

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| shipment_id | UUID | FK `shipment`, UQ |
| mission_id | UUID | FK `mission` |
| method | VARCHAR(15) | SIGNATURE, OTP, PHOTO |
| recipient_name | VARCHAR(150) | |
| signature_url / photo_url | TEXT | stockage objet privé |
| otp_verified | BOOLEAN | |
| cod_collected_amount | NUMERIC(14,2) | |
| delivered_at | TIMESTAMPTZ | NN |
| location | GEOGRAPHY(Point) | |

**incident**

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| tenant_id | UUID | FK `tenant`, NN |
| shipment_id / parcel_id / mission_id / vehicle_id | UUID | FK (optionnels) |
| type | VARCHAR(20) | LOSS, DAMAGE, ABSENT, BREAKDOWN, REFUSAL, DELAY, ACCIDENT |
| description | TEXT | |
| evidence_urls | TEXT[] | |
| status | VARCHAR(15) | OPEN, ESCALATED, RESOLVED |
| reported_by | UUID | FK `employee` |
| created_at / resolved_at | TIMESTAMPTZ | |

**customs_document**

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| shipment_id | UUID | FK `shipment`, NN |
| doc_type | VARCHAR(20) | COMMERCIAL_INVOICE, CN22, CN23, PACKING_LIST, CERTIFICATE_OF_ORIGIN |
| hs_code | VARCHAR(12) | |
| description | VARCHAR(255) | |
| quantity | INTEGER | |
| declared_value | NUMERIC(14,2) | |
| currency | CHAR(3) | |
| origin_country | CHAR(2) | |
| duties_payer | VARCHAR(10) | SENDER, RECIPIENT |
| customs_status | VARCHAR(20) | DRAFT, SUBMITTED, CLEARED, HELD, REJECTED |
| file_url | TEXT | |

### 3.8 Paiement, commission, règlement

**payment**

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| booking_id | UUID | FK `booking`, NN |
| psp_reference | VARCHAR(100) | UQ (webhooks dédupliqués) |
| method | VARCHAR(15) | CARD, BANK_TRANSFER, WALLET, COD |
| amount | NUMERIC(14,2) | NN |
| currency | CHAR(3) | NN |
| status | VARCHAR(20) | PENDING, AUTHORIZED, CAPTURED, FAILED, PARTIALLY_REFUNDED, REFUNDED, DISPUTED |
| attempt_number | SMALLINT | nouvelle tentative |
| created_at / captured_at | TIMESTAMPTZ | |

**refund**

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| payment_id | UUID | FK `payment`, NN |
| booking_id | UUID | FK `booking`, NN |
| amount | NUMERIC(14,2) | NN |
| currency | CHAR(3) | |
| reason | VARCHAR(50) | |
| psp_reference | VARCHAR(100) | UQ |
| status | VARCHAR(15) | PENDING, COMPLETED, FAILED |

**commission** — commission LogiFlow sur une réservation

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| booking_id | UUID | FK `booking`, UQ, NN |
| tenant_id | UUID | FK `tenant`, NN |
| odoo_rule_ref | VARCHAR(50) | règle Odoo appliquée |
| rate_percent | NUMERIC(5,2) | ex. 10.00 |
| base_amount / commission_amount / carrier_gross_amount | NUMERIC(14,2) | 200 → 20 + 180 |
| currency | CHAR(3) | |
| adjusted_amount | NUMERIC(14,2) | après remboursement / litige |
| odoo_sync_status | VARCHAR(15) | PENDING, SENT, ACKNOWLEDGED, FAILED |

**settlement** et **settlement_line** — reversement au transporteur

| Colonne (settlement) | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| tenant_id | UUID | FK `tenant`, NN |
| period_start / period_end | DATE | |
| gross_amount / commission_total / refunds_total / net_amount | NUMERIC(14,2) | |
| currency | CHAR(3) | |
| psp_payout_reference | VARCHAR(100) | UQ |
| odoo_ref | VARCHAR(50) | |
| status | VARCHAR(15) | PENDING, ELIGIBLE, ON_HOLD, PROCESSING, PAID, FAILED, RECONCILED |

`settlement_line` : id, settlement_id (FK), booking_id (FK, UQ par règlement), amount, commission_id (FK).

### 3.9 Avis et support

**review**

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| booking_id | UUID | FK `booking`, UQ (un avis par réservation livrée) |
| customer_id / carrier_id | UUID | FK, NN |
| rating | SMALLINT | CHECK 1..5 |
| comment / carrier_reply | TEXT | |
| moderation_status | VARCHAR(15) | PENDING, APPROVED, REJECTED |

**support_ticket_reference** — lien vers le ticket Odoo Helpdesk

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| odoo_ticket_id | VARCHAR(50) | UQ |
| opened_by_user_id | UUID | FK `app_user` |
| tenant_id / booking_id / shipment_id / parcel_id | UUID | FK (optionnels) |
| category | VARCHAR(20) | LOST, DAMAGED, DELAY, PAYMENT, SUBSCRIPTION, OTHER |
| status | VARCHAR(20) | OPEN, IN_PROGRESS, WAITING_CUSTOMER, ESCALATED, RESOLVED, CLOSED |
| last_synced_at | TIMESTAMPTZ | |

### 3.10 Abonnements, quotas, audit, intégration

**subscription_entitlement** — droits techniques synchronisés depuis Odoo

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| tenant_id | UUID | FK `tenant`, NN |
| odoo_subscription_ref | VARCHAR(50) | |
| plan_code | VARCHAR(30) | NN |
| entitlement_version | INTEGER | UQ (tenant_id, entitlement_version) |
| features | JSONB | fonctionnalités activées |
| quotas | JSONB | {users, vehicles, shipments_monthly, api_calls, ai_tokens} |
| valid_from / valid_to / grace_until | TIMESTAMPTZ | |
| status | VARCHAR(15) | TRIAL, ACTIVE, PAST_DUE, SUSPENDED, CANCELLED |

**usage_counter**

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| tenant_id | UUID | FK `tenant`, NN |
| metric | VARCHAR(20) | USERS, VEHICLES, SHIPMENTS, API_CALLS, AI_TOKENS |
| period_start / period_end | DATE | UQ (tenant_id, metric, period_start) |
| used_value / limit_value | BIGINT | contrôle côté serveur |

**audit_event**

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| tenant_id | UUID | FK `tenant` (nul pour actions globales) |
| actor_user_id | UUID | FK `app_user` |
| action | VARCHAR(50) | NN |
| entity_type / entity_id | VARCHAR / UUID | |
| correlation_id | VARCHAR(64) | |
| ip_address | INET | |
| details | JSONB | |
| occurred_at | TIMESTAMPTZ | NN |

**outbox_event** — outbox transactionnelle (événements vers Odoo, PSP, partenaires)

| Colonne | Type | Contraintes |
|---|---|---|
| id | UUID | PK |
| aggregate_type / aggregate_id | VARCHAR / UUID | |
| event_type | VARCHAR(50) | BookingConfirmed, ShipmentDelivered, CommissionCalculated… |
| payload | JSONB | NN |
| status | VARCHAR(15) | PENDING, SENT, FAILED, DEAD |
| attempts | SMALLINT | retries avec backoff |
| created_at / sent_at | TIMESTAMPTZ | |

## 4. Cardinalités principales

| Relation | Cardinalité |
|---|---|
| app_user → customer | 1 — 0..1 |
| app_user → employee | 1 — 0..n (multi-organisations) |
| customer_organization → customer | 1 — 1..n |
| tenant → carrier | 1 — 1 |
| tenant → agency, hub, vehicle, driver, employee | 1 — 0..n |
| carrier → service_offer → rate_card | 1 — 0..n — 0..n |
| customer → booking | 1 — 0..n (chez plusieurs transporteurs) |
| quote → booking | 1 — 0..1 |
| booking → shipment | 1 — 1..n |
| shipment → parcel | 1 — 1..n |
| shipment → transport_leg | 1 — 1..n (ordonnés par `sequence`) |
| transport_leg → mission | 1 — 0..n |
| mission ↔ parcel | n — n (via `mission_parcel`) |
| mission → driver_assignment | 1 — 0..n (historique des réaffectations) |
| shipment → tracking_event | 1 — 0..n |
| shipment → proof_of_delivery | 1 — 0..1 |
| booking → payment → refund | 1 — 0..n — 0..n |
| booking → commission | 1 — 0..1 |
| settlement → settlement_line → booking | 1 — 1..n — 1 |
| booking → review | 1 — 0..1 |
| tenant → subscription_entitlement | 1 — 0..n (versionné) |

## 5. Diagramme entité-association (Mermaid)

```mermaid
erDiagram
    APP_USER ||--o| CUSTOMER : "est"
    APP_USER ||--o{ EMPLOYEE : "travaille pour"
    CUSTOMER_ORGANIZATION ||--o{ CUSTOMER : "regroupe"
    CUSTOMER ||--o{ ADDRESS : "enregistre"
    TENANT ||--|| CARRIER : "profil public"
    TENANT ||--o{ EMPLOYEE : "emploie"
    TENANT ||--o{ AGENCY : "possède"
    TENANT ||--o{ HUB : "possède"
    TENANT ||--o{ VEHICLE : "possède"
    TENANT ||--o{ DRIVER : "emploie"
    EMPLOYEE ||--o| DRIVER : "est"
    CARRIER ||--o{ SERVICE_OFFER : "propose"
    TENANT ||--o{ COVERAGE_ZONE : "couvre"
    SERVICE_OFFER ||--o{ RATE_CARD : "tarifé par"
    CUSTOMER ||--o{ QUOTE : "demande"
    SERVICE_OFFER ||--o{ QUOTE : "calculé pour"
    QUOTE ||--o| BOOKING : "accepté en"
    CUSTOMER ||--o{ BOOKING : "réserve"
    TENANT ||--o{ BOOKING : "reçoit"
    BOOKING ||--|{ SHIPMENT : "contient"
    SHIPMENT ||--|{ PARCEL : "contient"
    SHIPMENT ||--|{ TRANSPORT_LEG : "découpé en"
    TENANT ||--o{ TRANSPORT_LEG : "opère"
    TRANSPORT_LEG ||--o{ MISSION : "exécuté par"
    MISSION ||--o{ MISSION_PARCEL : "traite"
    PARCEL ||--o{ MISSION_PARCEL : "traité par"
    MISSION ||--o{ DRIVER_ASSIGNMENT : "affectée"
    DRIVER ||--o{ DRIVER_ASSIGNMENT : "reçoit"
    VEHICLE ||--o{ DRIVER_ASSIGNMENT : "utilisé"
    SHIPMENT ||--o{ TRACKING_EVENT : "suivi par"
    SHIPMENT ||--o| PROOF_OF_DELIVERY : "prouvé par"
    SHIPMENT ||--o{ CUSTOMS_DOCUMENT : "accompagné de"
    SHIPMENT ||--o{ INCIDENT : "concerne"
    BOOKING ||--o{ PAYMENT : "payé par"
    PAYMENT ||--o{ REFUND : "remboursé par"
    BOOKING ||--o| COMMISSION : "génère"
    TENANT ||--o{ SETTLEMENT : "reçoit"
    SETTLEMENT ||--|{ SETTLEMENT_LINE : "détaille"
    BOOKING ||--o{ SETTLEMENT_LINE : "réglé dans"
    BOOKING ||--o| REVIEW : "évalué par"
    BOOKING ||--o{ SUPPORT_TICKET_REFERENCE : "litige"
    TENANT ||--o{ SUBSCRIPTION_ENTITLEMENT : "droits"
    TENANT ||--o{ USAGE_COUNTER : "consomme"
    TENANT ||--o{ AUDIT_EVENT : "journalise"
```

## 6. Index et contraintes importantes

- `booking(tenant_id, status, created_at)`, `booking(customer_id, created_at)` : files de demandes et historique client.
- `shipment(tracking_number)` UQ, `shipment(tenant_id, status)`.
- `tracking_event(shipment_id, occurred_at)`, `tracking_event(idempotency_key)` UQ.
- `coverage_zone.area`, `address.location`, `tracking_event.location` : index GiST.
- `service_offer(status, scope)` + `rate_card(service_offer_id, valid_from, valid_to)` pour la recherche marketplace.
- Index partiel : `driver_assignment(driver_id) WHERE status = 'ACCEPTED'` pour détecter les conflits.
- RLS : politique `tenant_id = current_setting('app.tenant_id')::uuid` sur les tables privées (vehicle, driver, employee, agency, hub, rate_card, mission, incident, usage_counter).
- Transitions d'états validées côté serveur : un événement tardif ne fait pas revenir une expédition `DELIVERED`, `RETURNED`, `LOST` ou `CANCELLED` vers un état antérieur.

## 7. Ce qui reste dans Odoo (pas dans cette base)

CRM, devis SaaS, abonnements commerciaux, factures, comptabilité, helpdesk, documents/signature, règles de commission, conformité transporteur. Spring Boot n'en garde que les références (`odoo_ref`, `odoo_ticket_id`, `odoo_rule_ref`, `odoo_subscription_ref`) et les droits synchronisés.
