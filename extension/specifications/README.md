# LogiFlow — Spécifications métier par acteur

**Version :** 1.0 (brouillon pour validation)
**Date :** 15/12/2026
**Backend :** `logisphere` (Java Spring Boot, monolithe modulaire)
**Sources :** `extension/LogiFlow_Specifications_Fonctionnelles.md`, `extension/conception_bdd/conception_base_de_donnees.md`, diagramme de classes (`extension/conception_bdd/images/`).

Ce dossier décrit **ce que fait l'application pour chaque acteur** et **comment elle gère chaque fonction logistique** (devis, réservation, collecte, transit, hub, douane, livraison, retour, incident, paiement, commission, règlement, support, abonnement).

Il est écrit pour une démarche **Spec-Driven Development** (par exemple GitHub Spec Kit) : chaque fichier acteur peut servir d'entrée à `/specify`, puis `/plan` et `/tasks`.

---

## 1. Organisation du dossier

| Fichier | Acteur(s) | Application |
|---|---|---|
| `README.md` | Vue d'ensemble, glossaire, workflows de bout en bout | — |
| `00_regles_transverses.md` | Règles communes à tous les acteurs (états, sécurité, finance, multi-tenant) | Toutes |
| `01_visiteur_et_destinataire.md` | Visiteur anonyme, destinataire invité | Marketplace |
| `02_client_particulier.md` | Client particulier (B2C) | Marketplace |
| `03_client_professionnel_b2b.md` | Client professionnel, e-commerçant, membres d'organisation | Marketplace + API |
| `04_administrateur_transporteur.md` | Administrateur du tenant transporteur | Business |
| `05_commercial_transporteur.md` | Commercial (offres, tarifs, clients propres, demandes) | Business |
| `06_dispatcher.md` | Dispatcher / planificateur | Business |
| `07_agent_agence_hub.md` | Agent d'agence, de point relais ou de hub | Business |
| `08_chauffeur.md` | Chauffeur / livreur | Driver (mobile) |
| `09_responsable_flotte.md` | Responsable flotte | Business |
| `10_comptable_transporteur.md` | Comptable du transporteur | Business |
| `11_partenaire_et_douane.md` | Transporteur partenaire / sous-traitant, fonction douane | Business + API |
| `12_exploitant_logiflow_admin_conformite.md` | Super administrateur, conformité, commercial LogiFlow | Odoo Super Admin |
| `13_finance_logiflow.md` | Équipe finance LogiFlow | Odoo |
| `14_support_logiflow.md` | Support LogiFlow, auditeur | Odoo Helpdesk |
| `15_systemes_externes.md` | Odoo, PSP, assistant IA, plateformes e-commerce, systèmes partenaires | Intégrations |

---

## 2. Contexte

LogiFlow est une **marketplace logistique** doublée d'un **TMS SaaS multi-tenant** :

- Les **clients** (particuliers et entreprises) comparent des transporteurs, demandent un devis, réservent, paient et suivent leurs colis.
- Chaque **transporteur** dispose d'un espace SaaS isolé (un *tenant*) pour gérer offres, tarifs, flotte, chauffeurs, hubs, missions, incidents et finances opérationnelles.
- Les **chauffeurs** exécutent les missions depuis une application mobile qui fonctionne hors connexion.
- L'**exploitant LogiFlow** administre la plateforme dans **Odoo** (CRM, abonnements, conformité, commissions, factures, support).
- Le **backend Spring Boot** est la source de vérité opérationnelle ; **Odoo** est la source de vérité commerciale et comptable ; le **PSP** (prestataire de paiement) est la source de vérité des flux d'argent.

Périmètre MVP recommandé : **national Maroc**, colis standards, transporteurs vérifiés. L'international est prévu dans le modèle (segments, douane, devises) mais activé plus tard.

---

## 3. Acteurs

| Acteur | Type | Rôle technique | Données accessibles |
|---|---|---|---|
| Visiteur | Humain anonyme | — | Catalogue public, simulation de prix |
| Destinataire invité | Humain anonyme | Jeton `guest_tracking_token` | Suivi d'une seule expédition, sans données privées |
| Client particulier | Humain | `customer.type = INDIVIDUAL` | Ses réservations, adresses, paiements, tickets |
| Client professionnel | Humain | `customer.type = BUSINESS`, `org_role = OWNER/MEMBER` | Réservations de son organisation |
| Administrateur transporteur | Humain | `employee.role = ADMIN` | Tout son tenant |
| Commercial transporteur | Humain | `SALES` | Offres, tarifs, clients propres, demandes |
| Dispatcher | Humain | `DISPATCHER` | Missions, affectations, tracking |
| Agent agence / hub | Humain | `AGENT` | Colis et scans de son site |
| Comptable transporteur | Humain | `ACCOUNTANT` | Paiements, commissions, règlements, COD |
| Responsable flotte | Humain | `FLEET_MANAGER` | Véhicules, chauffeurs, documents |
| Chauffeur | Humain | `DRIVER` | Uniquement ses missions affectées |
| Partenaire / sous-traitant | Organisation | `operator_tenant_id` d'un segment | Uniquement ses segments |
| Super admin / conformité / commercial LogiFlow | Humain interne | Rôles Odoo | Tenants, dossiers, plans, offres à valider |
| Finance LogiFlow | Humain interne | Rôle Odoo | Commissions, règlements, factures |
| Support LogiFlow / auditeur | Humain interne | Rôle Odoo | Tickets, accès minimal ; lecture des journaux |
| Odoo, PSP, IA, e-commerce | Systèmes | Comptes de service | Selon contrat d'API |

---

## 4. Glossaire

| Terme | Définition | Table |
|---|---|---|
| Tenant | Espace SaaS isolé d'un transporteur | `tenant` |
| Carrier | Profil public du transporteur sur la marketplace | `carrier` |
| Offre de service | Produit vendu (express, standard, relais, fret…) | `service_offer` |
| Grille tarifaire | Prix par zone/poids, versionnée par dates d'effet | `rate_card` |
| Zone de couverture | Zone géographique desservie ou exclue | `coverage_zone` |
| Devis | Calcul de prix figé, versionné, avec date d'expiration | `quote` |
| Poids taxable | max(poids réel, poids volumétrique = L×l×h / diviseur) | `quote.chargeable_weight_kg` |
| Réservation | Engagement commercial client ↔ transporteur | `booking` |
| Expédition | Envoi d'une origine vers une destination, avec numéro de suivi | `shipment` |
| Colis | Unité physique avec code-barres unique | `parcel` |
| Segment | Portion de trajet opérée par un transporteur (lui-même ou partenaire) | `transport_leg` |
| Mission | Travail terrain : collecte, transfert, livraison, retour | `mission` |
| Affectation | Chauffeur + véhicule attribués à une mission | `driver_assignment` |
| Événement de suivi | Scan, position, remise, livraison… | `tracking_event` |
| POD | Preuve de livraison (signature, OTP, photo) | `proof_of_delivery` |
| COD | Paiement à la livraison collecté par le chauffeur | `shipment.cod_amount` |
| Commission | Part LogiFlow sur une réservation marketplace | `commission` |
| Règlement | Reversement périodique au transporteur | `settlement` |
| Droits (entitlements) | Plan, fonctionnalités et quotas synchronisés depuis Odoo | `subscription_entitlement` |
| Outbox | File transactionnelle d'événements vers systèmes externes | `outbox_event` |

---

## 5. Matrice acteurs × fonctions logistiques

Légende : **C** crée / exécute, **V** valide / décide, **L** lecture, **—** aucun accès.

| Fonction | Client | Admin T. | Commercial | Dispatcher | Agent | Chauffeur | Flotte | Comptable | Partenaire | LogiFlow |
|---|---|---|---|---|---|---|---|---|---|---|
| Offres et tarifs | L | V | C | L | — | — | — | L | — | V (publication) |
| Devis | C | L | C (manuel) | — | — | — | — | L | — | — |
| Réservation | C | V | V | L | L | — | — | L | — | L (supervision) |
| Paiement | C | L | — | — | — | — | — | L | — | L |
| Étiquetage / pesée | L | L | — | L | C | — | — | — | — | — |
| Planification missions | — | L | — | C | — | L | L | — | — | — |
| Affectation chauffeur | — | V | — | C | — | Accepte | L | — | — | — |
| Collecte | L | L | — | L | C (dépôt) | C | — | — | — | — |
| Hub / transfert | L | L | — | L | C | C | — | — | C (son segment) | — |
| Douane | C (déclaration) | L | — | L | C (documents) | — | — | — | C | — |
| Livraison / POD | L / C (OTP) | L | — | L | C (relais) | C | — | — | C | — |
| Incident | C (réclamation) | V | — | V | C | C | C (panne) | L | C | L |
| Retour | C (demande) | V | — | C | C | C | — | L | — | — |
| COD | Paie | L | — | — | C (remise) | C (encaisse) | — | V | — | L |
| Commission / règlement | — | L | — | — | — | — | — | L | — | C / V |
| Avis | C | Répond | — | — | — | — | — | — | — | Modère |
| Support | C | C | C | C | C | — | — | C | C | Traite |
| Abonnement / quotas | — | L / demande | — | — | — | — | — | L | — | C |

---

## 6. Workflows logistiques de bout en bout

### 6.1 Expédition nationale marketplace (cas nominal)

```mermaid
sequenceDiagram
    actor Cl as Client
    participant MP as Marketplace
    participant BE as Backend Spring Boot
    participant PSP as Prestataire paiement
    actor Tr as Transporteur (Business)
    actor Di as Dispatcher
    actor Ch as Chauffeur
    participant OD as Odoo

    Cl->>MP: Recherche (origine, destination, poids, dimensions)
    MP->>BE: GET offres compatibles
    BE-->>MP: Offres publiées + devis calculés
    Cl->>MP: Choisit une offre (devis non expiré)
    MP->>BE: POST booking (DRAFT → QUOTED → PENDING_PAYMENT)
    BE->>PSP: Autorisation paiement
    PSP-->>BE: Webhook AUTHORIZED
    BE->>BE: booking → PENDING_ACCEPTANCE
    BE->>Tr: Nouvelle demande (SLA de réponse)
    Tr->>BE: Accepte
    BE->>BE: booking → CONFIRMED, shipment CREATED, colis + étiquettes
    BE->>PSP: Capture
    BE->>OD: Outbox BookingConfirmed + CommissionCalculated
    Di->>BE: Planifie mission PICKUP + affectation
    Ch->>BE: Scan collecte (PICKED_UP)
    Ch->>BE: Scans transit (IN_TRANSIT)
    Ch->>BE: OUT_FOR_DELIVERY puis POD (DELIVERED)
    BE->>Cl: Notification livraison + invitation à évaluer
    BE->>BE: Ligne de règlement éligible
```

**Étapes et états :**

| # | Étape | Acteur | Réservation | Expédition | Paiement |
|---|---|---|---|---|---|
| 1 | Recherche et comparaison | Client | — | — | — |
| 2 | Choix du devis | Client | DRAFT → QUOTED | — | — |
| 3 | Saisie adresses, colis, créneau | Client | QUOTED | — | — |
| 4 | Paiement | Client / PSP | PENDING_PAYMENT | — | PENDING → AUTHORIZED |
| 5 | Demande transmise | Système | PENDING_ACCEPTANCE | — | AUTHORIZED |
| 6 | Acceptation | Commercial / auto | CONFIRMED | CREATED | CAPTURED |
| 7 | Étiquettes imprimées, colis prêt | Client / Agent | CONFIRMED | READY_FOR_PICKUP | — |
| 8 | Collecte | Chauffeur | — | PICKED_UP | — |
| 9 | Transit, hubs | Chauffeur / Agent | — | IN_TRANSIT | — |
| 10 | Tournée de livraison | Chauffeur | — | OUT_FOR_DELIVERY | — |
| 11 | Livraison prouvée | Chauffeur | — | DELIVERED | — |
| 12 | Éligibilité règlement | Système | — | — | Règlement ELIGIBLE |
| 13 | Avis / litige | Client | — | — | — |

### 6.2 Refus du transporteur

PENDING_ACCEPTANCE → REJECTED (motif obligatoire) → annulation de l'autorisation PSP (ou remboursement si capturé) → notification client avec proposition d'offres alternatives.
Si le transporteur ne répond pas dans le SLA : refus automatique avec motif `SLA_EXPIRED`.

### 6.3 Échec de livraison et retour

OUT_FOR_DELIVERY → DELIVERY_FAILED (motif normalisé + preuve) → décision du dispatcher :
- **Nouvelle tentative** : nouvelle mission DELIVERY → OUT_FOR_DELIVERY.
- **Mise en relais** : livraison vers agence / point relais, le destinataire retire avec OTP.
- **Retour expéditeur** : RETURNING → création d'une expédition inverse (`return_of_shipment_id`) → RETURNED.

### 6.4 Expédition internationale multi-segments

1. Devis international : prix garanti séparé des droits estimés, taux de change et date figés.
2. Le client saisit la déclaration (contenu, code HS, valeur, origine, payeur des droits).
3. L'expédition est découpée en segments ordonnés : collecte locale (transporteur) → hub export → segment aérien/maritime (partenaire) → dédouanement → livraison locale (partenaire étranger).
4. Chaque remise entre opérateurs est un **HANDOVER** prouvé (scan + photo/document) ; le segment suivant démarre.
5. Blocage douane : CUSTOMS_HOLD avec action requise (document manquant, droits à payer) ; reprise IN_TRANSIT après `customs_status = CLEARED`.
6. Le partenaire ne voit que son segment.

### 6.5 Cycle de vie du transporteur

Prospect CRM (Odoo) → dossier DRAFT → UNDER_REVIEW (conformité) → APPROVED → contrat et abonnement → PROVISIONING (appel idempotent `POST /internal/tenants`) → ACTIVE (admin invité) → offres validées → publication marketplace. Suspension : plus de nouvelles réservations, les expéditions en cours continuent. Clôture : données conservées selon politique.

### 6.6 Finance d'une réservation

Exemple : prix 200 MAD, commission 10 %.
`payment CAPTURED 200` → `commission 20 / carrier_gross 180` → livraison → `settlement_line 180` dans le règlement de la période → versement PSP → `PAID` → rapprochement Odoo → `RECONCILED`.
Remboursement partiel de 50 : la commission est recalculée sur 150 (15 / 135) et la ligne de règlement ajustée.

---

## 7. Utilisation avec un outil de Spec-Driven Development

1. **Constitution** (`/constitution`) : reprendre `00_regles_transverses.md` (multi-tenant, montants décimaux, dates UTC, transitions validées côté serveur, idempotence, audit).
2. **Specify** (`/specify`) : une spécification par fonctionnalité. Chaque user story porte un identifiant (`US-CLI-03`, `US-DSP-02`…) et des critères d'acceptation au format *Étant donné / Quand / Alors*.
3. **Clarify** : les points marqués `[À CLARIFIER]` sont les décisions ouvertes à trancher avant le plan.
4. **Plan** (`/plan`) : les modules Spring Modulith cités dans chaque fichier (`booking`, `dispatch`, `tracking`…) donnent le découpage technique.
5. **Tasks** : chaque règle `RG-…` devient au moins un test.

**Conventions d'identifiants :**

| Préfixe | Acteur |
|---|---|
| VIS / DST | Visiteur / destinataire |
| CLI | Client particulier |
| B2B | Client professionnel |
| ADM | Administrateur transporteur |
| COM | Commercial transporteur |
| DSP | Dispatcher |
| AGT | Agent agence / hub |
| DRV | Chauffeur |
| FLT | Responsable flotte |
| CPT | Comptable transporteur |
| PRT | Partenaire / douane |
| LFA | Exploitant LogiFlow (admin, conformité, commercial) |
| FIN | Finance LogiFlow |
| SUP | Support LogiFlow |
| SYS | Systèmes externes |
| TR | Règle transverse |

`US-xxx-nn` = user story, `RG-xxx-nn` = règle de gestion, `CA` = critère d'acceptation.

---

## 8. Phases de livraison

| Phase | Acteurs principaux | Fichiers |
|---|---|---|
| 1 — Fondations | Admin transporteur, exploitant LogiFlow, client | 02, 04, 12 |
| 2 — Marketplace nationale | Visiteur, client, commercial | 01, 02, 03, 05 |
| 3 — Opérations | Dispatcher, agent, chauffeur, flotte | 06, 07, 08, 09 |
| 4 — ERP et finance | Comptable, finance LogiFlow, support | 10, 13, 14 |
| 5 — IA et intégrations | Systèmes externes, B2B API | 03, 15 |
| 6 — International | Partenaire, douane | 11 |
