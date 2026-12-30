# logisphere — Architecture backend

Monolithe modulaire Spring Boot 4.2 / Spring Modulith 2.2 / Java 21. Un seul JAR, une seule base PostgreSQL
avec **un schéma par module**. Odoo garde sa propre base : le backend n'y accède que par API.

Sources : `extension/skills/SKILL.md` (règles d'architecture) et `extension/conception_bdd/` (modèle de données).

## 1. Organisation d'un module (architecture en couches)

```text
org/saas/logisphere/<module>/
  package-info.java            @ApplicationModule + dépendances autorisées
  controller/                  REST : reçoit la requête, valide le DTO, appelle le service
  service/                     logique applicative, transactions, contrôle d'accès, événements, listeners
  dto/                         requêtes, réponses et événements (records)
  infrastructure/
    entity/                    entités JPA (avec leurs règles métier), énumérations d'états
    repository/                interfaces Spring Data JPA
    client/                    clients externes (payment, odoointegration, externalintegration, notification, document)
```

`identity/config/` contient en plus la sécurité (chaînes de filtres, JWT, clé d'API interne).

**Sens des appels :** `controller → service → repository → entity`. Un contrôleur n'utilise jamais un
repository ni une entité ; un service renvoie des DTO, jamais une entité. Vérifié par `ArchitectureTest`.

**Entre modules :** seuls `service` et `dto` sont visibles des autres modules (`@NamedInterface`).
Un module déclare ce qu'il utilise, par exemple `allowedDependencies = {"shared", "tenant::service", "tenant::dto"}`.
Appels synchrones : injection du service de l'autre module (ex. `CarrierService` → `TenantService.requireMembership`).
Appels asynchrones : `ApplicationEventPublisher.publishEvent(dto)` puis `@ApplicationModuleListener` dans le service de l'autre module.

`shared` est le seul module ouvert (`Type.OPEN`) : identifiants UUIDv7 (`Ids`), `BaseEntity`, `AuditableEntity`,
`Money`, `IsoCodes`, `LifecycleStatus`, `GeoPoint`, `TransportMode`, exceptions HTTP (`NotFoundException`…),
`ApiExceptionHandler`. Il ne contient aucune table.

Les entités sont encapsulées : pas de setters, fabriques nommées (`Booking.draft`, `Tenant.register`…) et méthodes
métier (`confirm`, `cancel`…) qui vérifient les transitions d'état. Les agrégats à forte concurrence
(booking, shipment, dispatch, payment, settlement, tenant) ont `@Version` : une écriture depuis une copie
périmée est refusée (`ObjectOptimisticLockingFailureException`, HTTP 409).

## 2. Modules et entités

| Module (schéma) | Entités | Règles clés |
|---|---|---|
| identity | AppUser, RefreshToken, OneTimeToken | Email normalisé unique, mot de passe BCrypt, verrouillage après 5 échecs, jetons stockés en SHA-256 |
| tenant | Tenant (+ TenantSettings), Employee | Inscription → validation Odoo, provisioning idempotent (`provisioning_key`), une appartenance par tenant/utilisateur, au moins un ADMIN actif |
| subscription | SubscriptionEntitlement, UsageCounter | Versions Odoo croissantes, quota consommé par UPDATE conditionnel atomique |
| customer | Customer, CustomerOrganization, Address, ShipmentImportBatch, ShipmentRequest, ApiKey | Adresses non modifiables (référencées par les réservations) ; B2B : au moins un OWNER actif, membre retiré sans accès, carnet dédupliqué, import idempotent par référence commande, clés d'API hachées (SHA-256) |
| carrier | Carrier, Agency, Hub, CoverageZone | Profil public séparé des données privées |
| marketplace | ServiceOffer | Cycle DRAFT → PENDING_VALIDATION → PUBLISHED / SUSPENDED ; catalogue public des transporteurs (RG-VIS-01/02), capacités de flotte et avis fournis par fleet et review via `FleetCapabilitiesProvider` / `PublicReviewsProvider` (inversion de dépendance, pas de cycle) |
| pricing | RateCard, Quote | Poids taxable, prix minimum, devis figé, expiration et propriétaire vérifiés |
| booking | Booking | Snapshot devis/commission, création idempotente (client + clé) |
| shipment | Shipment, Parcel, TransportLeg, ProofOfDelivery, Incident | États finaux sans régression, partenaire limité à ses segments, jeton invité non devinable |
| fleet | Vehicle | Immatriculation unique par tenant, documents expirés = non affectable |
| driver | Driver | Rattaché à un employé du tenant |
| dispatch | Mission, DriverAssignment, MissionParcel | Une affectation active par mission (index partiel unique), requête de conflits |
| tracking | TrackingEvent | Ajout seul, `idempotency_key` unique |
| customs | CustomsDocument | Aucune garantie de conformité |
| payment | Payment, Refund, PaymentWebhookReceipt | Référence PSP unique par prestataire, remboursements ≤ capturé, webhooks dédupliqués |
| settlement | Commission, Settlement, SettlementLine | Montants immuables, totaux recalculés, une seule devise |
| review | Review | Une note 1–5 par réservation |
| support | SupportTicketReference | Odoo propriétaire du ticket, synchro plus ancienne ignorée |
| notification | Notification, NotificationPreference | `deduplication_key` unique |
| analytics | DailyCarrierMetric | Modèle de lecture uniquement |
| odoointegration | OutboxEvent, InboxMessage, ExternalIdMapping | Outbox avec backoff, inbox idempotente |
| externalintegration | WebhookSubscription, WebhookDelivery | HTTPS obligatoire, référence de secret seulement |
| document | DocumentMetadata | Métadonnées seulement, stockage objet privé |
| audit | AuditEvent | Ajout seul |

## 3. Graphe de dépendances

Flèche = le module consommateur peut utiliser l'API publique du fournisseur. Tous dépendent de `shared`.
Graphe vérifié sans cycle par `ArchitectureTest` ; aujourd'hui les modules ne s'échangent que des UUID.

```mermaid
flowchart LR
    tenant --> identity
    subscription --> tenant
    customer --> identity & carrier
    carrier --> tenant
    marketplace --> carrier & subscription & tenant
    pricing --> marketplace & carrier & tenant
    booking --> pricing & marketplace & customer & carrier & subscription & tenant
    shipment --> booking
    fleet --> tenant
    driver --> tenant & identity
    dispatch --> shipment & fleet & driver
    tracking --> shipment & dispatch
    customs --> shipment
    payment --> booking
    settlement --> payment & booking & shipment
    review --> shipment & customer
    support --> customer & shipment
    notification --> identity
    analytics --> booking & shipment & settlement
    odoointegration --> tenant & subscription & carrier & settlement & support
    externalintegration --> booking & shipment
    document --> tenant
    document --> booking
    document --> shipment
```

Les diagrammes PlantUML générés par Spring Modulith sont écrits dans `target/spring-modulith-docs/` à chaque
exécution des tests.

## 4. Diagrammes entité-association

Les clés étrangères inter-schémas sont limitées et délibérées : `tenant_id → tenant.tenant`,
utilisateurs → `identity.app_user`, et quelques liens structurants (expédition → réservation,
mission → segment, affectation → chauffeur/véhicule). Les autres références entre modules sont de simples UUID.

### Identité, tenants, clients, transporteurs

```mermaid
erDiagram
    APP_USER ||--o| CUSTOMER : "est"
    APP_USER ||--o{ EMPLOYEE : "travaille pour"
    TENANT ||--o{ EMPLOYEE : "emploie"
    CUSTOMER_ORGANIZATION ||--o{ CUSTOMER : "regroupe"
    CUSTOMER ||--o{ ADDRESS : "enregistre"
    CUSTOMER_ORGANIZATION ||--o{ ADDRESS : "facturation"
    TENANT ||--|| CARRIER : "profil public"
    TENANT ||--o{ AGENCY : "possède"
    TENANT ||--o{ HUB : "possède"
    TENANT ||--o{ COVERAGE_ZONE : "couvre"
    TENANT ||--o{ SUBSCRIPTION_ENTITLEMENT : "droits"
    TENANT ||--o{ USAGE_COUNTER : "consomme"
```

### Offres, devis, réservations

```mermaid
erDiagram
    CARRIER ||--o{ SERVICE_OFFER : "propose"
    SERVICE_OFFER ||--o{ RATE_CARD : "tarifé par"
    RATE_CARD ||--o{ QUOTE : "calcule"
    CUSTOMER ||--o{ QUOTE : "demande"
    QUOTE ||--o| BOOKING : "accepté en"
    CUSTOMER ||--o{ BOOKING : "réserve"
    TENANT ||--o{ BOOKING : "reçoit"
    BOOKING ||--o| REVIEW : "évalué par"
```

### Opérations, suivi, douane

```mermaid
erDiagram
    BOOKING ||--|{ SHIPMENT : "contient"
    SHIPMENT ||--|{ PARCEL : "contient"
    SHIPMENT ||--|{ TRANSPORT_LEG : "découpé en"
    SHIPMENT ||--o| SHIPMENT : "retour de"
    TRANSPORT_LEG ||--o{ MISSION : "exécuté par"
    MISSION ||--o{ MISSION_PARCEL : "traite"
    PARCEL ||--o{ MISSION_PARCEL : "traité par"
    MISSION ||--o{ DRIVER_ASSIGNMENT : "affectée"
    DRIVER ||--o{ DRIVER_ASSIGNMENT : "reçoit"
    VEHICLE ||--o{ DRIVER_ASSIGNMENT : "utilisé"
    EMPLOYEE ||--o| DRIVER : "est"
    SHIPMENT ||--o{ TRACKING_EVENT : "suivi par"
    SHIPMENT ||--o| PROOF_OF_DELIVERY : "prouvé par"
    SHIPMENT ||--o{ INCIDENT : "concerne"
    SHIPMENT ||--o{ CUSTOMS_DOCUMENT : "accompagné de"
```

### Finance, support, intégrations

```mermaid
erDiagram
    BOOKING ||--o{ PAYMENT : "payé par"
    PAYMENT ||--o{ REFUND : "remboursé par"
    BOOKING ||--o| COMMISSION : "génère"
    TENANT ||--o{ SETTLEMENT : "reçoit"
    SETTLEMENT ||--|{ SETTLEMENT_LINE : "détaille"
    BOOKING ||--o{ SETTLEMENT_LINE : "réglée dans"
    APP_USER ||--o{ SUPPORT_TICKET_REFERENCE : "ouvre"
    APP_USER ||--o{ NOTIFICATION : "reçoit"
    TENANT ||--o{ WEBHOOK_SUBSCRIPTION : "configure"
    WEBHOOK_SUBSCRIPTION ||--o{ WEBHOOK_DELIVERY : "envoie"
```

## 5. Migrations

Flyway, `src/main/resources/db/migration`, un fichier par module dans l'ordre des dépendances :
`V1` schémas, `V2` identity … `V25` audit, `V26` authentification locale et inscription des transporteurs, `V27`–`V30` opérations transporteur
(profil et archivage des véhicules, règles de permis, planification des missions, résolution des incidents), `V33` espace
client professionnel (type d'activité, appartenance des membres, carnet dédupliqué, lots d'import, demandes
d'expédition, clés d'API), `V34` canal `MANUAL` des demandes d'expédition (un seul colis saisi dans l'espace pro), `V35` conditions de réservation
des offres (mode d'acceptation, délai de réponse, plafond COD, devise, motif de refus de validation), `V36` règles et
index des grilles tarifaires, `V37` réservation d'une demande d'expédition (lien demande/offre, règlement, colis figé,
COD, numéro de suivi, échéance d'acceptation ; une seule réservation active par demande), `V38` snapshot d'admissibilité
et données de planification de la collecte dans shipment (historique exclu par défaut). Hibernate est en `ddl-auto: validate` : il ne crée rien,
il vérifie que les entités correspondent aux tables. Ne jamais modifier une migration déjà appliquée :
ajouter `V31__...`.

Profil `dev` (`SPRING_PROFILES_ACTIVE=dev`) : ajoute `db/dev-data/R__dev_seed_transporteur.sql`, un jeu de
données de démonstration (transporteur « Atlas Express », comptes `admin@ / dispatch@ / flotte@ / agent@ /
chauffeur1@atlas.test`, mot de passe `motdepasse42`). Ne jamais activer ce profil en production.

Démarrer la base de développement (PostGIS, port 5433) puis l'application :

```bash
cd erp && docker compose up -d logisphere-db
cd ../logisphere
export JWT_SECRET="$(openssl rand -base64 48)"        # obligatoire, ≥ 32 octets
export INTERNAL_API_KEY="$(openssl rand -hex 32)"      # obligatoire, partagée avec Odoo
DB_URL=jdbc:postgresql://localhost:5433/logisphere DB_USERNAME=logisphere DB_PASSWORD=<voir erp/.env> ./mvnw spring-boot:run
```

L'application refuse de démarrer si `JWT_SECRET` ou `INTERNAL_API_KEY` manque ou fait moins de 32 octets.

Les tests : `./mvnw verify`. Les tests d'intégration `LogisphereApplicationTests` et `OnboardingIntegrationTests`
démarrent PostgreSQL via Testcontainers ; ils sont ignorés si Docker n'est pas disponible.

## 6. Choix et hypothèses

- **Authentification locale** (choix du 2026-12-13, au lieu de l'OIDC recommandé par la skill) : voir §8.
- **Adresses des sites** (agence, hub) intégrées à la ligne du site ; `customer.address` ne sert qu'aux clients
  et organisations (la conception prévoyait une table commune avec `tenant_id`).
- **Géographie** : latitude/longitude `NUMERIC(9,6)` au lieu de `GEOGRAPHY` ; polygones de zones non stockés.
- **Listes** (`postal_codes`, `evidence_urls`) en `JSONB` au lieu de `TEXT[]`.
- **Codes ISO** en `VARCHAR(2/3)` + `CHECK` au lieu de `CHAR`.
- **Statuts ajoutés** : `Quote.status` (ISSUED/ACCEPTED/EXPIRED/CANCELLED) et `Payment.CANCELLED`
  (annulation d'autorisation) ; colonnes ajoutées : `provider` (paiement), `cod_currency`, `rating_count`,
  `idempotency_key` (réservation), `tenant_id` (document douanier), détail brut/commission/remboursement par ligne
  de reversement.
- `version` en `BIGINT` (`Long`) sur les tables à forte concurrence.

## 7. Limites connues

- **Pas encore de RLS PostgreSQL** : l'isolation repose sur `tenant_id` et les requêtes filtrées
  (ex. `MissionRepository.findById(tenantId, id)`). L'isolation n'est donc **pas encore de niveau production**.
- Contrôleurs et services implémentés pour identity, tenant, customer, carrier, fleet, driver, dispatch,
  incidents (shipment), subscription (quotas) et audit ; les autres modules ont un contrôleur et un service vides.
- Le quota `USERS` n'est pas consommé lors des invitations (tenant ne dépend pas de subscription) ; seul `VEHICLES` l'est.
- Pas de contrôle de capacité (poids/volume des colis) lors de l'affectation, pas de tables de maintenance ni de coûts.
- La fermeture d'un site ne vérifie pas les missions encore planifiées depuis ce site.
- Les identifiants mission/véhicule d'un incident ne sont pas recoupés avec l'expédition.
- Pas d'envoi d'email : le lien d'activation est écrit dans les logs (`LoggingActivationLinkSender`), donc le jeton apparaît dans les logs — à remplacer avant la production.
- Pas de réinitialisation de mot de passe oublié (le type de jeton `PASSWORD_RESET` existe), pas de MFA, pas de limitation de débit par IP sur `/auth/login` (seul le verrouillage par compte existe).
- Événements publiés via `ApplicationEventPublisher` et généralement consommés par `@ApplicationModuleListener`, **sans registre
  de publication** : un événement est perdu si l'application s'arrête entre le commit et l'écouteur
  (ex. activation des invitations après `UserActivated`). Ajouter `spring-modulith-starter-jpa` + sa table.
  Exception validée pour le ticket 01 du workflow shipment : création critique de l'expédition et du colis
  via `@TransactionalEventListener(BEFORE_COMMIT)`, dans la transaction de confirmation de la réservation.
- Envoi vers Odoo par l'outbox (module `odoointegration`) : `PaymentService` et `SettlementService` ne publient pas
  encore `PaymentCaptured`, `RefundCompleted`, `CommissionCalculated`, `SettlementReconciled` ; les écouteurs de
  l'outbox et le module Odoo sont prêts, ils partiront dès que ces services les publieront.
- Pas de rôle PostgreSQL séparé migrations / exécution.
- **Client professionnel (B2B)** : les lignes importées (CSV, API ou saisie) deviennent des *demandes d'expédition*
  `READY`, réservées depuis l'espace pro chez l'offre choisie (§10). Pas encore : réservation automatique d'un lot
  selon sa stratégie (moins cher / transporteur imposé) sans passer par l'écran, devis par API (`quotes:read`), étiquettes et manifeste PDF (US-B2B-05),
  paiement sur compte (US-B2B-06, à clarifier Odoo/PSP), webhooks clients (US-B2B-09), connecteurs e-commerce
  (US-B2B-10). Tableau de bord et COD calculés sur les demandes : statuts COD « collecté / reversé » et taux de
  livraison à brancher sur `shipment` / `settlement`. Limite de débit des clés en mémoire (une instance).
- Entités de la skill non reprises : Role/Permission/Invitation, BookingItem/StatusHistory, ServiceAvailability,
  OfferRestriction, VehicleDocument/MaintenanceRecord, DriverLicense/Availability (champs sur Driver), Route/RouteStop,
  Geofence/GpsPosition, LedgerEntry/PayoutReference, CodCollection, DeliveryAttempt.

## 8. Authentification et inscription

**Jetons.** `POST /api/v1/auth/login` renvoie un JWT d'accès HS256 (15 min, `sub` = id utilisateur, `email`)
signé avec `JWT_SECRET`, et un jeton de rafraîchissement opaque (30 j). Seule l'empreinte SHA-256 du jeton de
rafraîchissement est stockée ; il change à chaque `/refresh`. Réutiliser un ancien jeton révoque toutes les
sessions de l'utilisateur. Le JWT ne contient ni tenant ni rôle : ils sont relus en base à chaque requête
(`TenantApi.requireMembership`), donc une révocation de rôle est immédiate.

**Mots de passe.** BCrypt (coût 12), 10 à 72 octets, au moins une lettre et un chiffre. Après 5 échecs le
compte est verrouillé 15 min ; le message d'erreur est identique pour un email inconnu et un mauvais mot de passe.

**API interne.** `/internal/**` (Odoo) est une chaîne de sécurité séparée : en-tête `X-Internal-Api-Key`
comparé en temps constant à `INTERNAL_API_KEY`.

```mermaid
sequenceDiagram
    participant B as App Business
    participant API as Spring Boot
    participant O as Odoo
    B->>API: POST /api/v1/carriers/register
    Note over API: AppUser ACTIVE + Tenant UNDER_REVIEW<br/>+ Employee ADMIN + Carrier HIDDEN
    B->>API: POST /api/v1/auth/login
    O->>API: GET /internal/tenants/pending
    alt validé
        O->>API: POST /internal/tenants/{id}/approve {odooRef}
        Note over API: Tenant ACTIVE
    else refusé
        O->>API: POST /internal/tenants/{id}/reject {reason}
        B->>API: POST /api/v1/tenants/{id}/resubmit
    end
    B->>API: settings, employees, agencies, hubs, coverage-zones, profile
    B->>API: POST .../carrier/profile/submit
    O->>API: POST /internal/carriers/{tenantId}/publish
```

| Endpoint | Accès |
|---|---|
| `POST /api/v1/auth/login · refresh · logout · activate` | public |
| `GET/PUT /api/v1/auth/me`, `POST /api/v1/auth/password` | JWT |
| `POST /api/v1/customers/register/individual · business` | public |
| `GET/POST /api/v1/customers/me`, `PUT …/me/consent`, `PUT …/me/organization`, `GET/POST …/me/organization/members`, `GET/POST …/me/addresses` | JWT (organisation : OWNER) |
| `POST /api/v1/carriers/register` | public |
| `GET /api/v1/public/marketplace/carriers` (recherche : `q`, `city`, `serviceType`, `homePickup`, `relayDropoff`, `cod`, `minRating`, `sort` RATING/DELAY/NAME, page), `GET /api/v1/public/marketplace/carriers/{carrierId}` (fiche : offres publiées, zones, capacités de flotte agrégées sans véhicule individuel, avis approuvés ; 404 si non publié ou entreprise inactive) | public (lecture seule) |
| `GET /api/v1/tenants/mine`, `GET /api/v1/tenants/{id}`, `POST …/{id}/invitation/accept` | JWT, membre |
| `PUT …/{id}/settings`, `POST …/{id}/resubmit`, `GET/POST …/{id}/employees`, `PUT …/employees/{e}/role`, `POST …/employees/{e}/disable · reactivate` | ADMIN |
| `GET/PUT /api/v1/tenants/{id}/carrier/profile` | lecture : membre ; écriture : ADMIN ou SALES |
| `POST …/carrier/profile/submit · hide`, `POST …/carrier/agencies · hubs · coverage-zones`, `POST …/{site}/close`, `DELETE …/coverage-zones/{z}` | ADMIN (listes : membre) |
| `GET /internal/tenants/pending`, `POST /internal/tenants` (idempotent par `provisioningKey`), `GET /internal/tenants/{id}`, `POST /internal/tenants/{id}/approve · reject · suspend {reason} · activate (alias reactivate) · close` (rejouables) | clé interne |
| `PUT /internal/tenants/{id}/entitlements` (version croissante : APPLIED / ALREADY_APPLIED / STALE_IGNORED), `GET /internal/tenants/{id}/usage` | clé interne |
| `GET /internal/carriers/pending`, `POST /internal/carriers/{tenantId}/publish · reject · block` | clé interne |
| `POST /api/v1/support-tickets`, `GET /api/v1/support-tickets`, `GET /api/v1/support-tickets/{id}` (ticket transmis à Odoo par l'outbox, numéro Odoo ensuite) | JWT (tenant : membre) |
| `POST /api/v1/tenants/{id}/subscription/change-requests` (demande transmise au commercial Odoo) | ADMIN, compte ACTIVE |
| `PUT /internal/support-tickets/{odooTicketId}/status` (daté : APPLIED / STALE_IGNORED) | clé interne |
| `GET /internal/odoo/outbox?status=`, `GET /internal/odoo/outbox/stats`, `POST /internal/odoo/outbox/{id}/retry`, `POST /internal/odoo/outbox/relay` | clé interne |

**Spring Boot → Odoo (outbox, spéc. 15, RG-TR-41/44).** Les événements `TenantRegistered`, `TenantResubmitted`,
`PlanChangeRequested`, `PaymentCaptured`, `RefundCompleted`, `CommissionCalculated`, `SettlementReconciled` et
`SupportTicketRequested` sont écrits dans `odoointegration.outbox_event` **dans la transaction métier**
(`@TransactionalEventListener(BEFORE_COMMIT)`). Le relais (`OutboxRelay`, toutes les 5 s) réserve les lignes dues
(`FOR UPDATE SKIP LOCKED` + bail, ordre garanti par agrégat), appelle `POST {ODOO_BASE_URL}/logiflow/api/v1/events`
**hors transaction** (en-têtes `X-LogiFlow-Api-Key`, `Idempotency-Key` = id de l'événement, `X-Correlation-Id`,
`X-Odoo-Database`), puis : SENT ; échec transitoire (réseau, délai, 5xx, 401/403/404/409/429) → backoff
`min(2^n × 5 s, 1 h)` + gigue ; refus 400/422 ou 10 échecs → DEAD + alerte (log ERROR, métrique
`logisphere.odoo.outbox{outcome=dead}`, audit `ODOO_OUTBOX_DEAD`), relance par `/internal/odoo/outbox/{id}/retry`.
Configuration : `ODOO_BASE_URL`, `ODOO_API_KEY` (par défaut `INTERNAL_API_KEY`), `ODOO_DATABASE`, `ODOO_RELAY_ENABLED`.

Client entreprise : `register/business` (inscription **séparée** de celle des transporteurs) crée le compte du
responsable, l'organisation (ICE de 15 chiffres au Maroc, sinon identifiant fiscal ; type d'activité `COMPANY`,
`ECOMMERCE`, `IMPORT_EXPORT_AGENT`, `FREIGHT_FORWARDER`, `INDUSTRIAL`, `OTHER`), son adresse de facturation et le
profil `OWNER`. Le propriétaire invite des collaborateurs (`MEMBER`) qui activent leur compte via le lien reçu.

### Espace client professionnel (spec 03)

Toutes les routes sous `/api/v1/customers/me/organization` exigent un JWT ; l'organisation est relue en base à
chaque requête (jamais transmise par le client). Codes : 403 `BUSINESS_ACCOUNT_REQUIRED`, `MEMBERSHIP_REVOKED`,
`OWNER_REQUIRED` ; 404 hors organisation ; 409 `DUPLICATE_RECIPIENT`, `ALREADY_MEMBER`, `INVALID_TRANSITION` ;
422 `LAST_OWNER`, `CSV_*`, `CARRIER_*`, `INVALID_PERIOD`.

| Route | Rôles |
|---|---|
| `GET /me/organization` | OWNER, MEMBER |
| `PUT /me/organization` (raison sociale, ICE, facturation, type d'activité), `GET/POST /members`, `PUT /members/{id}/role`, `DELETE /members/{id}` (retrait, au moins un OWNER) | OWNER |
| `GET/POST /recipients`, `POST /recipients/import` (CSV), `DELETE /recipients/{id}` (archivage) | OWNER, MEMBER |
| `GET /shipment-imports/template`, `POST /shipment-imports` (CSV, idempotent), `GET /shipment-imports[/{id}]`, `GET /shipment-imports/{id}/errors.csv` | OWNER, MEMBER |
| `GET /shipment-requests`, `POST /shipment-requests` (un seul colis, canal `MANUAL`, référence générée si absente, option « enregistrer le destinataire »), `POST /shipment-requests/{id}/cancel` | OWNER, MEMBER (toute l'organisation) |
| `GET /dashboard`, `GET /dashboard/export.csv` (journalisé), `GET /cod` | OWNER, MEMBER |
| `GET/POST /api-keys`, `POST /api-keys/{id}/revoke` (valeur affichée une seule fois) | OWNER |
| `GET /api/v1/carriers/published` (transporteurs publiés, choix du transporteur d'un lot) | JWT |

**API publique B2B** (`/api/v1/integration/**`, chaîne de sécurité dédiée, en-tête `X-Api-Key`, pas de JWT) :
`GET /me`, `POST /shipment-requests` (droit `bookings:write`, en-tête `Idempotency-Key` obligatoire : rejeu → 200
avec la demande initiale), `GET /shipment-requests/{orderReference}` (droit `tracking:read`). Clé inconnue, révoquée
ou expirée → 401 `INVALID_API_KEY` ; limite de débit → 429 `RATE_LIMITED` + `Retry-After` ; chaque appel est compté
et journalisé (`B2B_API_CALL`, identifiant de clé seulement).

## 9. Opérations transporteur (API)

Contrat complet : `docs/openapi.yaml` (exporté depuis `/v3/api-docs.yaml`, Swagger UI sur `/swagger-ui.html`).
Toutes les routes sont sous `/api/v1/tenants/{tenantId}` ; listes paginées `{content, page, size, totalElements, totalPages}` ;
erreurs `ProblemDetail` avec un `code` stable (`STALE_VERSION`, `QUOTA_EXCEEDED`, `PLATE_ALREADY_EXISTS`,
`LICENSE_CATEGORY_MISMATCH`, `VEHICLE_NOT_ASSIGNABLE`, `ASSIGNMENT_CONFLICT`, `VALIDATION_ERROR` + `errors`…).

| Route | Rôles |
|---|---|
| `GET/POST /vehicles`, `GET /vehicles/document-alerts`, `GET/PUT /vehicles/{id}`, `POST /vehicles/{id}/maintenance · out-of-service · return-to-service · archive` | lecture : FLEET_MANAGER, DISPATCHER ; écriture : FLEET_MANAGER |
| `GET/POST /drivers`, `GET /drivers/license-alerts`, `GET/PUT /drivers/{id}`, `PUT /drivers/{id}/vehicle` | FLEET_MANAGER (lecture aussi DISPATCHER) |
| `GET /drivers/me`, `POST /drivers/me/shift/start · end` | DRIVER |
| `GET /operations/overview`, `GET/POST /missions`, `GET /missions/{id}`, `PUT /missions/{id}/schedule`, `POST /missions/{id}/assign · cancel` | DISPATCHER (lecture aussi FLEET_MANAGER) |
| `GET /my-missions`, `POST /my-missions/{id}/accept · decline · start · complete · fail` | DRIVER |
| `GET/POST /incidents`, `GET /incidents/{id}`, `POST /incidents/{id}/escalate · resolve` | DISPATCHER, AGENT, FLEET_MANAGER, DRIVER (selon l'action) |
| `GET /subscription/usage` | ADMIN, ACCOUNTANT |
| `GET /audit-events` | ADMIN |

ADMIN a toujours accès. Tâche planifiée : véhicules aux documents expirés mis hors service chaque nuit
(`logisphere.jobs.fleet-expiry-cron`, désactivable par `JOBS_ENABLED=false`). CORS : `CORS_ALLOWED_ORIGINS`
(par défaut `http://localhost:5173,http://localhost:3000`).

## 10. Offres, tarification et réservation (API)

**Offres du transporteur** (`/api/v1/tenants/{tenantId}/offers`, ADMIN et SALES, spec 05 US-COM-03) : `GET`, `POST`,
`GET/PUT /{offerId}`, `POST /{offerId}/submit · suspend · resume?version=`. Cycle `DRAFT → PENDING_VALIDATION →
PUBLISHED ⇄ SUSPENDED`. La soumission exige une zone de couverture non exclue et une grille valide aujourd'hui ou plus
tard (RG-COM-01, vérifiée par le module pricing via l'interface `OfferPricingCheck` : pas de cycle
marketplace → pricing). Modération LogiFlow : `/internal/offers/pending`, `/{id}/publish`, `/{id}/reject`
(`X-Internal-Api-Key`). Une modification ne vaut que pour les nouveaux devis.

**Grilles tarifaires** (`/offers/{offerId}/rate-cards`, mêmes rôles, US-COM-04 / 06) : `GET`, `POST`,
`POST /{cardId}/close?lastDay=`, `DELETE /{cardId}` (grille future seulement), `POST /offers/{offerId}/simulate`
(devis exact non enregistré). Règles : pas de chevauchement poids × période × trajet (verrou `FOR UPDATE` sur l'offre),
une grille future de la même tranche termine l'actuelle la veille (hausse annoncée), date d'effet non passée, devise
de l'offre, zone exclue interdite. Calcul (`QuoteCalculator`) : poids taxable = max(réel, volumétrique), grille la plus
spécifique puis la plus récente, minimum de perception, surcharges (carburant %, zone éloignée, fragile, samedi),
assurance ad valorem, TVA `PRICING_VAT_RATE` (20 % par défaut), arrondi bancaire à 2 décimales.

**Estimation publique** : `GET /api/v1/public/marketplace/carriers/{carrierId}/estimate?originCity&destinationCity&weightKg…`
(sans compte) : offres chiffrées de la moins chère à la plus chère, puis indisponibles avec motif (`OUT_OF_ZONE`,
`NO_RATE`, `LIMITS_EXCEEDED`, `INTERNATIONAL_NOT_OFFERED`).

**Réservation par le client professionnel** (`/api/v1/customers/me/organization`) :
`GET /shipment-requests/{id}/offers` (comparateur, + motifs `CARRIER_IMPOSED`, `COD_NOT_ALLOWED`, `COD_CURRENCY`,
`COD_LIMIT_EXCEEDED`), `POST /bookings` (1 à 100 demandes READY → une réservation par demande, devis accepté et figé,
quota `SHIPMENTS` du transporteur consommé, demande `BOOKED`), `GET /bookings`, `GET /bookings/{id}`,
`POST /bookings/{id}/cancel?version=` (avant confirmation seulement : la demande redevient `READY`, quota rendu).
Offre en acceptation automatique → `CONFIRMED` avec numéro de suivi immédiat ; sinon `PENDING_ACCEPTANCE` avec
échéance = délai de réponse de l'offre ; règlement `ONLINE` → `PENDING_PAYMENT` (en attente du module payment).

**File du transporteur** (`/api/v1/tenants/{tenantId}/bookings`, ADMIN et SALES, US-COM-08) : `GET` (en attente triées
par échéance), `GET /{id}`, `POST /{id}/accept?version=`, `POST /accept` (lot ≤ 50, tout ou rien),
`POST /{id}/reject` (motif `ZONE_NOT_SERVED | CAPACITY | REFUSED_GOODS | OTHER` + commentaire). L'acceptation attribue
le numéro de suivi `LS` + 12 chiffres et publie `BookingConfirmed` : le module shipment crée l'expédition et son colis
avant commit, atomiquement avec la réservation (verrou sur la réservation et idempotence tenant/réservation/suivi).
Tâche `BookingSlaJob` (`logisphere.jobs.booking-sla-interval`, 1 min) : refus
automatique `SLA_EXPIRED` des demandes sans réponse, par lots de 50 en `FOR UPDATE SKIP LOCKED`.

**File de collectes à planifier** (US-DSP-01, tickets 01–02) : `GET /api/v1/tenants/{tenantId}/pickup-planning`,
ADMIN/DISPATCHER, pagination côté serveur. Dispatch vérifie l'appartenance au tenant et la portée agence, puis
exclut les colis liés à une mission PICKUP active via l'interface publique de shipment (lecture cohérente dans une
transaction). Le snapshot figé exige une offre STANDARD ou EXPRESS nationale routière, collecte à domicile et signature
sans COD ; les données historiques insuffisantes et les valeurs déclarées positives sont exclues tant que
le seuil OTP n'est pas configuré. Les critères sont appliqués en base avant pagination : agence autorisée/non affectée,
jour de collecte (ou de création en l'absence de créneau) dans le fuseau du tenant, ville de collecte, nom d'offre et
état. EXPRESS en tête, puis création et identifiant. Le type de service provient du snapshot confirmé, pas du nom de l'offre.

**Rattachement initial manuel** (ticket 03) : `POST /api/v1/tenants/{tenantId}/pickup-planning/{shipmentId}/assign-agency`
avec `agencyId` et `version` (exposée dans la file). Dispatch autorise uniquement ADMIN et DISPATCHER global,
vérifie l'agence active du tenant via carrier (verrou de lecture contre une fermeture concurrente), puis délègue à shipment
le contrôle de version, d'admissibilité et de l'état de collecte. L'agrégat shipment conserve son agence ; le verrou optimiste
garantit un seul rattachement. Audit `SHIPMENT_AGENCY_ASSIGNED` dans la même transaction. Aucune réaffectation ni allocation
automatique. Pas de nouvelle migration : V38 possède `agency_id` et l'expédition est déjà versionnée.
La migration V39 reconnaît les anciennes lignes déjà admissibles comme STANDARD ; aucune ligne précédemment exclue
n'est réactivée sans preuve. Pas de rattachement d'agence, création ni affectation de mission dans ce ticket.

  **Étiquette de colis privée** (ticket 04) : `GET /api/v1/customers/me/organization/bookings/{bookingId}/label`.
  Le module document contrôle la réservation confirmée de l'organisation via booking, puis obtient l'identité
  immuable du colis admissible via shipment sous verrou d'écriture. Le PDF vectoriel déterministe contient
  le numéro de suivi imprimé et encode exactement le barcode existant dans un QR Model 2 v2-L et un Code 128-B.
  Aucun stockage public, jeton invité ni nouveau numéro de suivi. Le rendu local en mémoire précède la transition
  CREATED → READY_FOR_PICKUP dans la même transaction ; exception = rollback. Le téléchargement authentifié
  est privé et non mis en cache. Il ne nécessite pas d'adaptateur S3 ; les futurs documents externes restent distincts.

  **Mission de collecte liée** (ticket 05) : `POST /api/v1/tenants/{tenantId}/pickup-planning/{shipmentId}/plan`,
  avec date, créneau UTC optionnel et version. Dispatch contrôle droits et périmètre d'agence. Shipment verrouille
  l'agrégat, contrôle l'état et crée/réutilise l'unique segment ROAD direct, opéré par le tenant propriétaire.
  Dispatch vérifie l'agence active, puis l'absence de mission PICKUP active pour ce colis sous le même verrou.
  La transaction READ_COMMITTED voit le commit du concurrent avant ce dernier contrôle. Création du segment
  éventuel, de la mission PLANNED liée au colis, événement et audit dans une seule transaction ; tout conflit
  annule l'ensemble. Une annulation ou un échec libère la file seulement si le colis attend toujours la collecte.
  Les missions autonomes restent sur leur endpoint historique.

  **Annulation et affectation (tickets 06-07)** : mission verrouillee en ecriture, puis shipment lie
  par son colis/segment/agence via une API publique Modulith. Aucun changement de garde, de statut ou de segment
  lors de l'annulation ; seuls la mission et son affectation changent. Un rejeu du meme motif est sans nouvel effet.
  Les affectations verrouillent ensuite chauffeur et vehicule dans cet ordre ; controle des conflits avec
  PROPOSED et ACCEPTED, puis proposition obligatoire. Un vehicule IN_USE par le chauffeur en service lui-meme
  reste utilisable, contrairement au vehicule IN_USE d'un autre chauffeur. Poids et volume du colis, permis,
  etat, documents et competences FRAGILE/ADR controles cote serveur. La chaine du froid n'est pas un attribut
  du colis dans ce parcours STANDARD/EXPRESS ; aucun besoin frigorifique n'est invente.
  Notification Modulith synchrone sans I/O : ecriture atomique d'une entree IN_APP dedupliquee
  par proposition/destinataire/template (V40), visible uniquement dans la boite chauffeur via
  GET /api/v1/tenants/{tenantId}/my-mission-notifications. Pas de push externe ni d'adresse/contact transmis.

  **Exécution chauffeur (tickets 08–10)** : le refus conserve l’affectation DECLINED et persiste une
  alerte IN_APP au dispatcher qui l’a proposée, dans la même transaction. Le démarrage exige ACCEPTED,
  chauffeur en service et véhicule affecté conforme. Le contact d’enlèvement provient de l’adresse
  immuable de la réservation ; GET pickup-contact est réservé au chauffeur actif, sans cache.
  Tracking vérifie le code stable de l’étiquette et la disponibilité du colis sans changer sa garde.
  Document V41 stocke une image JPEG/PNG privée (5 Mio, 12 millions de pixels, 10 fichiers par affectation)
  décodée et réencodée, sans métadonnées originales, sous identifiant lié à tenant/mission/affectation/acteur.
  Aucun accès par URL arbitraire ; téléchargement authentifié et sans cache. Le stockage PostgreSQL BYTEA
  est un choix borné pour cet incrément ; stockage objet, rétention et antivirus restent à industrialiser.
  Tracking confirme dans une transaction : verrou mission, clé d’idempotence et empreinte de la requête,
  validation du scan et des preuves, garde PICKED_UP (colis et expédition), segment STARTED, événement
  SCAN_PICKUP append-only, mission COMPLETED, chauffeur AVAILABLE, audit et notification dispatcher.
  Le rejeu identique rend le résultat initial ; la fin générique ne peut contourner les preuves.
  La notification est IN_APP transactionnelle, pas un envoi externe. L’interface permet caméra navigateur
  compatible, lecteur USB ou saisie du code, signature dessinée ou photo et photo de dommage si nécessaire.

  **Échec de collecte (ticket 11)** : le POST my-missions/{missionId}/fail reste compatible avec les
  missions autonomes. Pour une collecte liée, Tracking orchestre la transaction avec Dispatch et Shipment :
  verrou de mission, chauffeur authentifié affecté et ACCEPTED, IN_PROGRESS et en service, colis toujours
  CREATED/READY_FOR_PICKUP. Le motif ABSENT signifie expéditeur absent ; MISSING_PARCEL désigne le colis
  manquant. Les événements FAILED et notifications IN_APP sont atomiques avec la transition FAILED et la
  remise en disponibilité du chauffeur. Aucun scan SCAN_PICKUP, aucune modification de garde ni de segment.
  La clé d’idempotence est scopée par tenant et acteur (clé déterministe par mission sans en-tête pour
  compatibilité) ; même requête rejouée sans nouveau fait, même clé avec motif différent 422, nouvel échec
  d’une mission terminée 409. Le dispatcher voit le motif normalisé et peut planifier une nouvelle mission
  sur le même segment ; l’unicité des missions actives reste sous verrou Shipment.

  **Livraison directe (ticket 12)** : dispatcher planifie depuis la mission PICKUP COMPLETED
  effectivement scannée (POST /missions/{missionId}/plan-delivery, version source). Dispatch verrouille la
  mission source puis Shipment vérifie le colis et l’expédition PICKED_UP, l’agence et le segment ROAD
  direct STARTED du même tenant. Pas de seconde livraison active. Création DELIVERY et proposition du même
  chauffeur/véhicule atomiques, avec validations ressources et acceptation obligatoire. Pas de changement
  de garde ni de segment au démarrage. La réaffectation nominale conserve le couple de collecte ;
  les commandes génériques de fin/échec ne peuvent contourner les futures étapes de preuve de livraison.

  **Chargement direct (ticket 13)** : POST my-missions/{missionId}/scan-load sur DELIVERY IN_PROGRESS
  et ACCEPTED pour le chauffeur et son véhicule. Tracking verrouille la mission, contrôle la clé
  d’idempotence auteur/tenant et le colis PICKED_UP du segment STARTED puis appelle Shipment. Une transaction :
  garde IN_TRANSIT, événement SCAN_LOAD append-only (horodatages serveur et terrain), scan rattaché à la
  mission, audit. Index unique V42 pour une seule commande de chargement par mission. Un mauvais code ne
  change rien ; rejeu identique sans nouvel événement, contenu différent 422, nouvelle clé après chargement 409.
  Le compteur scannedParcelCount permet aux vues chauffeur et dispatcher d’indiquer le transit sans
  conclure la livraison. Le départ OUT_FOR_DELIVERY reste une commande distincte (ticket 14).

  **Départ et POD directs (tickets 14–15)** : Tracking verrouille la mission et contrôle tenant,
  chauffeur, affectation, véhicule et état. Le départ exige le chargement IN_TRANSIT et persiste
  OUT_FOR_DELIVERY, deliveryDepartedAt, audit et événement unique. Confirmation exige départ,
  barcode exact, nom et document de type DELIVERY_SIGNATURE appartenant à l'affectation et au colis.
  Le GPS reste uniquement dans le POD; distance Haversine calculée sur l'adresse de réservation
  si les coordonnées existent; justification exigée si indisponibles ou >500 m. V43 garantit une
  signature privée liée au POD unique, un événement par commande et une demande de notification
  par expédition et type. Les transitions DELIVERED, segment COMPLETED, mission COMPLETED et
  disponibilités chauffeur sont atomiques. Rejeu identique autorisé même après completion;
  une nouvelle commande ou un contenu différent ne modifie pas l'état final.
  Notification reçoit un événement interne synchrone et ajoute une demande durable dans
  notification.delivery_notice (PENDING si téléphone connu, MISSING_CONTACT sinon).
  Le fournisseur SMS réel n'est pas configuré : aucune demande n'est marquée envoyée artificiellement.
  Les signatures sont téléchargeables seulement par le chauffeur autorisé et les planificateurs
  du périmètre d'agence, sans cache. Business interroge un statut seul après contrôle de l'organisation
  de la réservation; aucun GPS ou contenu de preuve n'est exposé.

  **Echec et nouvelle tentative (tickets 16-17)** : V44 ajoute la date, le commentaire et la reference
  de photo privee DELIVERY_FAILURE_PHOTO sur la mission; Tracking exige un depart confirme, une
  raison normalisee, une photo pour ABSENT/DAMAGED et un commentaire pour OTHER. L'image est
  soumise aux controles Document V41, hors du suivi public. Une transaction verrouille mission, colis,
  expedition et segment; mission FAILED, colis et expedition DELIVERY_FAILED, segment STARTED,
  evenement FAILED unique par mission, audit et alerte interne au dispatcher; aucun POD de succes.
  La file d'echecs privee est reservee aux planificateurs du perimetre autorise, avec preuves
  telechargeables sans cache. Le dernier echec par colis est affiche avec le compteur et le plafond.

  V45 fige le plafond positif optionnel de l'offre dans le snapshot de reservation et dans
  l'expedition (3 par defaut). Une nouvelle mission manuellement affectee est liee a la precedente
  via retry_of_mission_id. Son acceptation, son demarrage et son scan de chargement ne changent
  pas DELIVERY_FAILED; seul le depart confirme cree OUT_FOR_DELIVERY et compte une tentative.
  Les brouillons, annulations et rejeux ne comptent pas. Sous verrou de la mission source et
  de Shipment, une seule livraison active est possible; le plafond bloque toute nouvelle
  tentative standard et affiche une decision dispatcher requise, sans retour ou frais automatiques.
  V45 deduplique les demandes de notification par evenement (au lieu du couple expedition/type),
  de sorte que chaque depart reel puisse produire une demande durable distincte.

  **Historique operationnel (ticket 18)** : la rubrique Suivi Business active les routes
  GET /api/v1/tenants/{tenantId}/shipments (recherche numero de suivi et pagination) et
  GET /api/v1/tenants/{tenantId}/shipments/{shipmentId}/history. Dispatch controle ADMIN/DISPATCHER,
  tenant et agence, puis Shipment fournit un DTO de l'etat reel, des colis et segments. Dispatch
  fournit les missions liees et toutes leurs affectations, sans exposer ses entites; Tracking lit
  le journal existant par shipmentId autorise, trie par occurredAt / receivedAt / id et compose
  une projection uniforme dans une transaction de lecture REPEATABLE_READ. Les faits tardifs
  restent affiches et ne recalculent pas la garde ni le statut. Les missions hors agence ne sont
  pas divulguees, les identites d'acteurs sont limitees aux employes de ce tenant.
  Les preuves de collecte, de livraison et d'echec sont les references validees rattachees au fait
  (pas les depots provisoires), filtrees par Document sur mission / tenant / colis / type / statut;
  les telechargements utilisent les endpoints prives existants. Aucun payload brut, GPS, telephone,
  jeton invite, URL de stockage ou fichier binaire n'est renvoye avec le journal.
  L'affichage React utilise les trois locales, le fuseau du tenant, un cache scope par utilisateur
  et perimetre, les etats vide/erreur et les liens depuis la collecte et la file des echecs.
  Aucune nouvelle migration ni regle d'ecriture de Tracking dans cet increment; les vues client
  et suivi public sont les projections séparées ci-dessous.

  **Suivi client et public (tickets 19-20)** : GET /api/v1/customers/me/bookings liste les
  réservations confirmées numérotées; GET /api/v1/customers/me/bookings/{bookingId}/history
  vérifie le propriétaire individuel ou l'organisation cliente active via Booking et Customer
  avant de résoudre l'expédition (même réservation, tenant et numéro). Les membres révoqués
  ne peuvent plus lire la liste ni le détail. Projection filtrée dans Tracking, en lecture
  REPEATABLE_READ : statut de Shipment, transporteur connu, ETA enregistrée, statut de chaque
  colis, événements métier ordonnés par occurredAt / receivedAt / id ; aucune position GPS,
  identité d'employé, mission, charge utile brute, adresse complète, coût ou référence de fichier.
  Le récapitulatif POD après livraison est limité à la méthode et à l'heure de remise.
  Marketplace inclut la liste et l'historique authentifiés; l'espace pro lie aussi le numéro
  de suivi de ses réservations au détail. Le parcours de création B2C reste hors incrément.

  GET /api/v1/public/tracking?trackingNumber=LS... est la seule nouvelle route anonyme :
  résolution exacte du numéro LS + 12 chiffres (casse indifférente, espaces extérieurs tolérés),
  DTO de trois champs status / lastCity / estimatedDeliveryAt, Cache-Control no-store.
  La ville connue vient uniquement d'un fait SCAN_PICKUP ou DELIVERED et de la ville figée
  de l'étape (aucune déduction à partir d'un plan, GPS, adresse complète ou ETA théorique).
  L'absence d'un fait ou d'une valeur fiable donne null; aucun état n'est recalculé.
  Le débit est compté sur une fenêtre glissante de 60 secondes, par adresse du pair HTTP,
  même pour les recherches invalides ou inconnues, configurable via TRACKING_PUBLIC_REQUESTS_PER_MINUTE
  (20 par défaut), 429 + Retry-After. Les en-têtes Forwarded non fiables sont ignorés. Le compteur
  mémoire est borné et atomique sur une instance; avant une mise en production multi-instance,
  prévoir un limiteur distribué et configurer un proxy de confiance qui résout l'adresse client
  sans accepter les en-têtes injectés. L'API n'expose aucun jeton destinataire : ticket 21 distinct.
  Les routes React Marketplace et l'entrée de suivi de la page d'accueil utilisent ce contrat,
  états vide/erreur/chargement et trois locales FR/EN/AR. Aucune migration nécessaire.

  **Suivi destinataire invité (ticket 21)** : le token aléatoire existant de 32 octets
  (256 bits, Base64URL, unique par Shipment) reste confidentiel. L'expéditeur autorisé
  consulte et révoque le lien via /api/v1/customers/me/bookings/{bookingId}/guest-tracking
  et POST /revoke. Le fragment #token=... n'est jamais transmis au serveur web ; l'écran
  Marketplace /marketplace/guest-tracking l'envoie dans X-Guest-Tracking-Token au seul
  endpoint GET /api/v1/public/tracking/guest (accès sans JWT). Ne jamais journaliser cet
  en-tête, le corps de la réponse de gestion, les paramètres SQL ou le corps du relais SMS
  (proxy/APM/HTTP inclus). Cache-Control no-store et Referrer-Policy no-referrer ; même
  limite IP que le suivi public. L'échec est uniforme (404) pour toute valeur indisponible.
  La projection dédiée n'expose que numéro, statut, transporteur, ETA connue, événements
  filtrés et méthode/date POD après DELIVERED. Aucun colis détaillé, paiement, GPS, document
  ni identité privée. V46 ajoute tracking_final_at fixé à la première transition finale,
  guest_tracking_revoked_at et l'outbox SMS. Expiration exacte à 30 jours (UTC) ; pour un
  historique DELIVERED on reprend delivered_at, les états finaux sans date attestée sont
  invalides (fail closed). Révocation définitive, sous verrou de l'expédition exacte.
  Notification transactionnelle : GuestTrackingNoticeRequested est synchrone, sans token;
  une seule ligne notification.guest_tracking_notice par shipment_id, même commit que
  Shipment. Absence de téléphone => MISSING_CONTACT. Le relais optionnel effectue un POST
  HTTPS JSON `{recipient, templateCode: GUEST_TRACKING_LINK, link}`, Bearer API key et
  Idempotency-Key `guest-tracking-{shipmentId}`. Il doit être relié à un prestataire qui
  honore cette clé sur les rejeux, y compris après timeout; seules les réponses 2xx marquent
  SENT (acceptation par le prestataire, pas garantie de réception). Les échecs sont retentés
  avec backoff, la ligne PENDING est verrouillée SKIP LOCKED, un lien devenu inutilisable
  est CANCELLED. Configuration : GUEST_TRACKING_BASE_URL (origine HTTPS Marketplace en prod),
  GUEST_SMS_ENABLED=false par défaut, GUEST_SMS_WEBHOOK_URL et GUEST_SMS_WEBHOOK_KEY.
  Sans prestataire, les demandes restent PENDING et l'expéditeur peut copier le lien depuis
  son historique, en FR/EN/AR et RTL. Aucune notification rétroactive pour les anciennes
  expéditions; leur lien valide reste partageable manuellement. En production, configurer
  un prestataire, les secrets, le redaction des logs et une limitation distribuée.

  **Concurrence et performance** : ordre de verrouillage unique (demandes triées par id → compteur de quota ;
refus/annulation/expiration : réservation → demande → compteur) pour éviter les interblocages ; `lock.timeout` 3 s ;
index unique partiel « une réservation active par demande » ; verrou optimiste `@Version` sur offres, réservations
et demandes (409 `STALE_VERSION`) ; tarification d'un lot en deux requêtes (grilles + zones de toutes les offres), quel
que soit le nombre de colis ; écritures JDBC par lots de 50 (`hibernate.jdbc.batch_size`, `order_inserts`).

**Hypothèses à valider** : adresse d'enlèvement = adresse de facturation de l'organisation ; règlement par défaut
`ON_ACCOUNT` pour le B2B ; TVA 20 % ; devis valable 24 h ; annulation client impossible après confirmation (passe par
le transporteur). Non traités : capacité journalière (US-COM-07), promotions, justificatif des offres SPECIALIZED,
commission plateforme.

