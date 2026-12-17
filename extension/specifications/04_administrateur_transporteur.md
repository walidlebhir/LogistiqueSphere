# 04 — Administrateur transporteur

**Application :** Business (React)
**Rôle technique :** `employee.role = ADMIN` sur un `tenant`
**Modules backend :** `tenant`, `carrier`, `identity`, `subscription`, `audit`, `integration`, `reporting` (+ lecture de tous les modules du tenant)
**Fonctions couvertes :** BUS-01, BUS-02, BUS-03, BUS-24, BUS-25, BUS-26, BUS-27, BUS-28

---

## 1. Rôle

Responsable de l'entreprise de transport sur LogiFlow. Il active l'espace, structure l'organisation (agences, hubs, employés, rôles), configure le profil marketplace, suit l'abonnement et les indicateurs. Il a tous les droits sur son tenant et uniquement sur son tenant.

## 2. Comment il arrive sur la plateforme

1. Un commercial LogiFlow qualifie le transporteur dans Odoo (CRM).
2. Le transporteur dépose son dossier (documents légaux, licences, assurances, RIB) — statut `DRAFT → UNDER_REVIEW`.
3. La conformité LogiFlow valide (`APPROVED`), le contrat et l'abonnement sont signés dans Odoo.
4. Odoo appelle `POST /internal/tenants` (idempotent) : `PROVISIONING → ACTIVE`, création du `tenant`, du `carrier` (`marketplace_status = HIDDEN`) et d'une invitation `employee` `ADMIN` (`INVITED`).
5. L'administrateur reçoit l'email d'invitation, crée ou relie son compte, active la MFA, puis `employee.status = ACTIVE`.

## 3. User stories

### 3.1 Onboarding

**US-ADM-01 — Compléter le dossier d'entreprise**
- CA1 : Saisie : raison sociale, RC, ICE, adresse du siège, représentant légal, licences de transport, attestations d'assurance (avec dates d'expiration), coordonnées bancaires.
- CA2 : Chaque document est versionné ; le statut par document est `À fournir / Soumis / Validé / Refusé / Expiré`.
- CA3 : Un document refusé affiche le motif ; je peux le resoumettre.
- CA4 : Je vois l'état global du dossier (`UNDER_REVIEW`, `APPROVED`…) synchronisé depuis Odoo.

**US-ADM-02 — Activer mon espace**
- CA1 : Après provisioning, un assistant de démarrage me guide : profil public → zones → première offre → première grille → premier employé.
- CA2 : Tant que le profil et au moins une offre ne sont pas validés par LogiFlow, `marketplace_status` reste `HIDDEN` ou `PENDING_VALIDATION`.

### 3.2 Organisation

**US-ADM-03 — Créer agences et hubs**
- CA1 : Agence : nom, code unique dans le tenant, adresse géolocalisée, horaires, point relais oui/non.
- CA2 : Hub : nom, code, adresse, capacité (m³).
- CA3 : Fermer un site (`CLOSED`) est refusé tant que des colis y sont en stock ou des missions planifiées y démarrent.

**US-ADM-04 — Inviter des employés et attribuer des rôles**
- CA1 : Invitation par email avec rôle (`ADMIN`, `SALES`, `DISPATCHER`, `AGENT`, `ACCOUNTANT`, `FLEET_MANAGER`, `DRIVER`) et périmètre (agence).
- CA2 : Le quota `USERS` est vérifié côté serveur ; au-delà, message « Quota atteint, demandez un changement d'offre ».
- CA3 : Je peux changer le rôle, le périmètre, désactiver (`DISABLED`) un employé ; ses sessions sont révoquées immédiatement.
- CA4 : Je ne peux pas me retirer le rôle ADMIN si je suis le dernier ADMIN actif.
- CA5 : Une même personne peut être employée de plusieurs tenants (comptes globaux).

**Matrice des permissions par rôle (référence pour l'implémentation RBAC) :**

| Permission | ADMIN | SALES | DISPATCHER | AGENT | ACCOUNTANT | FLEET_MANAGER | DRIVER |
|---|---|---|---|---|---|---|---|
| Organisation, employés, rôles | ✔ | | | | | | |
| Profil marketplace | ✔ | ✔ | | | | | |
| Offres, zones, tarifs | ✔ | ✔ | L | | L | | |
| Accepter/refuser réservations | ✔ | ✔ | | | | | |
| Commandes directes, clients propres | ✔ | ✔ | | ✔ (création) | | | |
| Colis : étiquetage, pesée, scans | ✔ | | ✔ | ✔ | | | ✔ (ses missions) |
| Missions, tournées, affectations | ✔ | | ✔ | | | L | L (siennes) |
| Flotte, documents véhicules | ✔ | | L | | | ✔ | |
| Chauffeurs (profil, documents) | ✔ | | L | | | ✔ | |
| Incidents | ✔ | L | ✔ | ✔ | L | ✔ (pannes) | ✔ (déclarer) |
| Finance, COD, règlements | ✔ | | | | ✔ | | |
| Abonnement, quotas | ✔ | | | | L | | |
| Reporting | ✔ | ✔ (commercial) | ✔ (ops) | | ✔ (finance) | ✔ (flotte) | |
| Intégrations API / webhooks | ✔ | | | | | | |
| Journal d'audit | ✔ | | | | | | |

### 3.3 Profil marketplace

**US-ADM-05 — Configurer le profil public**
- CA1 : Nom commercial, logo, description, contacts publics, horaires (`opening_hours` JSON), conditions générales.
- CA2 : Toute modification du nom, logo ou des CG d'un profil publié repasse en `PENDING_VALIDATION` si la politique LogiFlow l'exige ; l'ancienne version reste visible en attendant.

### 3.4 Réservations (supervision)

**US-ADM-06 — Paramétrer l'acceptation des demandes**
- CA1 : Mode d'acceptation par offre : **automatique** (si capacité disponible et zone couverte) ou **manuel**.
- CA2 : SLA de réponse configurable (ex. 2 h ouvrées) ; alerte à 75 % du délai ; refus automatique à l'expiration.

### 3.5 Abonnement et quotas

**US-ADM-07 — Consulter mon abonnement**
- CA1 : Plan, statut (`TRIAL`, `ACTIVE`, `PAST_DUE`, `SUSPENDED`), dates, fonctionnalités, quotas avec consommation (`usage_counter`) et jauges.
- CA2 : Factures d'abonnement et de commission consultables (lecture depuis Odoo).

**US-ADM-08 — Demander un changement d'offre**
- CA1 : Le bouton crée une demande dans Odoo (Sales) ; un nouveau jeu de droits arrive par `PUT /internal/tenants/{id}/entitlements` avec `entitlement_version` supérieure.
- CA2 : Une version de droits inférieure ou égale à la courante est ignorée (idempotence).

### 3.6 Reporting

**US-ADM-09 — Tableau de bord**
- CA1 : Taux de livraison au premier passage, délai moyen, taux d'échec par motif, coût par colis, utilisation de la flotte, note moyenne, CA brut / commissions / net.
- CA2 : Filtres par période, agence, offre ; export.

### 3.7 Intégrations et audit

**US-ADM-10 — API et webhooks du transporteur**
- CA1 : Clés API pour connecter son propre système (ERP, site) ; webhooks signés sur les événements de son tenant ; journal de synchronisation.
- CA2 : Disponible seulement si la fonctionnalité `api_access` est dans les droits.

**US-ADM-11 — Consulter le journal d'audit**
- CA1 : Recherche par utilisateur, action, entité, période ; export CSV.

**US-ADM-12 — Contacter le support LogiFlow**
- CA1 : Création d'un ticket (catégories : technique, abonnement, paiement, litige client) ; suivi et réponses.

## 4. Règles de gestion

| ID | Règle |
|---|---|
| RG-ADM-01 | Un tenant `SUSPENDED` : connexion possible, bandeau d'alerte, plus de nouvelles réservations marketplace ni de nouvelles invitations ; missions en cours exécutables. |
| RG-ADM-02 | Un tenant `CLOSED` : lecture seule pendant la durée de conservation, puis archivage. |
| RG-ADM-03 | Document légal expiré (assurance, licence) : alerte J-30 ; à expiration, LogiFlow peut passer `marketplace_status = BLOCKED`. |
| RG-ADM-04 | Le changement de coordonnées bancaires requiert une revalidation conformité et suspend les règlements jusqu'à validation (anti-fraude). |
| RG-ADM-05 | Toute action de l'admin est journalisée. |

## 5. Événements

`TenantProvisioned` (reçu), `EmployeeInvited`, `EmployeeRoleChanged`, `CarrierProfileSubmitted`, `PlanChangeRequested`, `EntitlementsUpdated` (reçu).

## 6. Questions ouvertes

- `[À CLARIFIER]` Rôles personnalisables ou liste fixe.
- `[À CLARIFIER]` Re-validation obligatoire ou non à chaque modification du profil public.
