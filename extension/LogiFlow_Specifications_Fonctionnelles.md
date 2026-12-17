# LogiFlow — Spécifications fonctionnelles

**Version :** 1.0 — Proposition de conception  
**Produit :** Global Logistics Marketplace & SaaS Platform  
**Périmètre :** transport national et international, marketplace B2C/B2B, TMS SaaS multi-tenant, administration Odoo et assistance IA.

## 1. Vision et modèle économique

LogiFlow met en relation les particuliers et entreprises souhaitant expédier des marchandises avec des transporteurs professionnels. Chaque transporteur dispose d'un espace SaaS indépendant pour gérer ses opérations. Odoo constitue le back-office de l'exploitant de LogiFlow, et non l'ERP interne de chaque transporteur.

Sources de revenus envisagées : abonnements transporteurs, commissions sur réservations marketplace, options premium, intégrations API, services white-label et mise en avant sponsorisée identifiée. Les prix, commissions, taxes et modalités contractuelles restent à valider.

## 2. Applications et acteurs

| Application | Acteurs | Technologie |
|---|---|---|
| Marketplace | Visiteur, particulier, client professionnel, destinataire | React / TypeScript |
| Business | Administrateur transporteur, commercial, dispatcher, agent agence, comptable, responsable flotte | React / TypeScript |
| Driver | Chauffeur, livreur | React Native |
| Super Admin | Exploitant SaaS, commercial, finance, support, conformité | Odoo + extensions Python |
| Backend commun | Services métier et intégrations | Java Spring Boot |
| Assistance IA | Clients, transporteurs, support | FastAPI, LangGraph, outils API/MCP |

## 3. Marketplace — espace client

| ID | Fonctionnalité | Règles et capacités |
|---|---|---|
| CLI-01 | Inscription et connexion | Compte global, vérification email/téléphone, récupération de compte, MFA optionnelle, consentements. |
| CLI-02 | Profil particulier/professionnel | Identité, coordonnées, adresses favorites, informations de facturation, organisation et collaborateurs B2B. |
| CLI-03 | Recherche transporteur | Origine, destination, pays, code postal, date, poids, dimensions, nature de marchandise, mode de transport. |
| CLI-04 | Comparaison | Prix total, devise, délai estimé, collecte, assurance, évaluations, restrictions et conditions; tri et filtres. |
| CLI-05 | Catalogue transporteurs | Profil public, zones couvertes, services, horaires, avis vérifiés, conditions et disponibilité. |
| CLI-06 | Devis | Calcul détaillé, poids taxable, suppléments, taxes estimées, durée de validité; devis manuel pour fret complexe. |
| CLI-07 | Réservation | Sélection d'offre, expéditeur, destinataire, créneau, instructions, validation du devis et conditions. |
| CLI-08 | Colis multiples | Plusieurs colis par expédition, dimensions et contenu individuels, référence unique par colis. |
| CLI-09 | Collecte/dépôt | Collecte à domicile ou dépôt en agence/point relais, selon offre. |
| CLI-10 | Paiement | Paiement via prestataire compatible, confirmation, échec, nouvelle tentative, remboursement; paiement à la livraison si proposé. |
| CLI-11 | Documents | Étiquette QR/code-barres, reçu, facture selon vendeur contractuel, bordereau et documents douaniers. |
| CLI-12 | Suivi | Timeline, statut, dernière position autorisée, estimation de livraison, événements de transit, preuve de livraison. |
| CLI-13 | Notifications | Email, SMS ou push selon préférences; collecte, retard, livraison, incident. |
| CLI-14 | Modification/annulation | Selon état, délai et conditions tarifaires; recalcul et remboursement éventuel. |
| CLI-15 | Livraison | Instructions, reprogrammation si autorisée, confirmation OTP/signature, consultation de la preuve. |
| CLI-16 | Réclamations | Colis perdu, endommagé, retard, paiement; pièces jointes, suivi du ticket et échanges. |
| CLI-17 | Retours | Demande de retour, devis, étiquette, suivi de l'expédition inverse. |
| CLI-18 | Évaluations | Avis après livraison vérifiée, modération et réponse du transporteur. |
| CLI-19 | Historique | Recherche, filtres, réexpédition, export et téléchargement des documents. |
| CLI-20 | Assistant IA | Recherche d'offres, suivi, explication des tarifs, FAQ, ouverture de ticket. |
| CLI-21 | E-commerce/B2B | Import CSV, création en masse, clés API à droits limités, webhooks, carnet de destinataires. |
| CLI-22 | Destinataire invité | Lien de suivi limité et sécurisé, sans accès aux données privées du compte expéditeur. |

## 4. Business — espace entreprise de transport

| ID | Fonctionnalité | Règles et capacités |
|---|---|---|
| BUS-01 | Onboarding | Dossier entreprise, documents légaux, licences, assurances, coordonnées bancaires; validation par LogiFlow avant publication. |
| BUS-02 | Organisation | Agences, hubs, départements, employés, invitations, rôles et permissions par périmètre. |
| BUS-03 | Profil marketplace | Logo, description, services, conditions, horaires, contacts publics. |
| BUS-04 | Couverture | Pays, régions, villes, codes postaux, corridors internationaux, zones exclues. |
| BUS-05 | Catalogue | Express, standard, collecte, relais, fret routier/aérien/maritime, services spécialisés selon autorisations. |
| BUS-06 | Tarification | Grilles par zone, poids, volume, distance, service, devise; minimum, suppléments, promotions et dates d'effet. |
| BUS-07 | Capacité | Disponibilités, limites de poids/dimensions, créneaux, jours fériés, capacité par ligne et véhicule. |
| BUS-08 | Commandes marketplace | File de demandes, acceptation automatique/manuelle, refus motivé, SLA de réponse. |
| BUS-09 | Commandes directes | Création d'expéditions hors marketplace, clients propres, imports en masse; commissions distinctes selon contrat. |
| BUS-10 | Gestion colis | Étiquetage, pesée, contrôle, scan, regroupement, séparation, inventaire de transit. |
| BUS-11 | Chauffeurs | Profil, documents, disponibilités, compétences, affectations, historique. |
| BUS-12 | Flotte | Véhicules, capacité, type, immatriculation, disponibilité, entretien, coûts et alertes documentaires. |
| BUS-13 | Dispatch | Missions de collecte, transfert et livraison; affectation manuelle ou assistée; prévention des conflits. |
| BUS-14 | Tournées | Regroupement, optimisation sous contraintes de capacité, créneaux et horaires; validation humaine. |
| BUS-15 | Hubs et agences | Réception, départ, stockage temporaire, manifeste, scan de transfert et chaîne de garde. |
| BUS-16 | Tracking | Carte des missions actives, historique des événements, alertes de retard, ETA. |
| BUS-17 | Partenaires | Sous-traitants autorisés, contrats, attribution de segments, échanges de statuts et preuves. |
| BUS-18 | International | Segments multimodaux, documents, statut douanier, partenaires étrangers, suivi de bout en bout. |
| BUS-19 | Incidents | Perte, dommage, absence, panne, refus, retard; preuves, escalade et résolution. |
| BUS-20 | Retours | Retour expéditeur, nouvelle tentative, réacheminement et coûts associés. |
| BUS-21 | Clients propres | Carnet clients, historique, contrats et tarifs négociés; isolation du tenant. |
| BUS-22 | Finance opérationnelle | Recettes, frais, commissions, remboursements, rapprochement des versements, export comptable. |
| BUS-23 | Paiement à la livraison | Montants à collecter, remise chauffeur, rapprochement et reversement selon contrat. |
| BUS-24 | Abonnement SaaS | Plan, quotas, consommation, factures Odoo, demande de changement d'offre. |
| BUS-25 | Reporting | Taux de livraison, délais, échecs, coût par colis, utilisation flotte, satisfaction. |
| BUS-26 | Support | Tickets vers LogiFlow, suivi, documentation et assistance IA. |
| BUS-27 | Intégrations | API, webhooks signés, connecteurs e-commerce et transporteurs externes, journaux de synchronisation. |
| BUS-28 | Audit | Historique des modifications, accès et actions sensibles; export selon permissions. |

## 5. Driver — application mobile

| ID | Fonctionnalité | Règles et capacités |
|---|---|---|
| DRV-01 | Authentification | Invitation par entreprise, session sécurisée, accès limité aux missions affectées. |
| DRV-02 | Disponibilité | Début/fin de service, disponibilité, véhicule attribué. |
| DRV-03 | Missions | Liste quotidienne, détails, priorité, acceptation si autorisée, historique. |
| DRV-04 | Navigation | Ordre des arrêts, itinéraire, adresse et contact nécessaires à la mission. |
| DRV-05 | Collecte | Scan colis, contrôle quantité/état, preuve de récupération, anomalie. |
| DRV-06 | Transit | Scan de chargement, déchargement, transfert et confirmation de remise au partenaire. |
| DRV-07 | GPS | Transmission pendant mission autorisée, fréquence configurable, information du chauffeur. |
| DRV-08 | Livraison | Scan, signature/OTP/photo selon règles, horodatage, preuve de livraison. |
| DRV-09 | Échec | Motif normalisé, preuve, reprogrammation ou retour selon décision du dispatcher. |
| DRV-10 | Encaissement | Enregistrement du montant COD, reçu, remise et rapprochement. |
| DRV-11 | Incidents | Panne, accident, colis endommagé, retard; alerte au responsable. |
| DRV-12 | Hors connexion | File locale chiffrée, synchronisation idempotente, gestion des conflits et indication des données non synchronisées. |
| DRV-13 | Notifications | Nouvelle mission, modification, annulation, message opérationnel. |

## 6. Odoo — Super Admin et gestion de LogiFlow

Odoo est réservé aux équipes internes de LogiFlow. Il possède sa propre base PostgreSQL. Il ne stocke pas l'ensemble des positions GPS ni les opérations détaillées de chaque transporteur. Les vues de supervision récupèrent des données agrégées ou autorisées via Spring Boot.

### 6.1 Modules standards

| ID | Module | Fonctionnalités |
|---|---|---|
| ERP-01 | CRM | Prospects transporteurs, pipeline, activités commerciales, conversion et suivi des contrats. |
| ERP-02 | Contacts | Entreprises partenaires, contacts de facturation, fournisseurs, références clients utiles à la comptabilité. |
| ERP-03 | Sales | Devis SaaS, contrats, options premium, remises et validation commerciale. |
| ERP-04 | Subscriptions | Plans, périodes d'essai, renouvellement, changement de plan, résiliation, échéances et revenu récurrent. |
| ERP-05 | Invoicing | Factures d'abonnement et de commission, avoirs, échéances, envoi des documents. |
| ERP-06 | Accounting | Journaux, rapprochement bancaire, taxes, écritures, créances et dettes, rapports financiers. |
| ERP-07 | Helpdesk | Tickets clients et transporteurs, catégories, priorité, SLA, affectation, escalade, satisfaction. |
| ERP-08 | Documents / Sign | Dossiers partenaires, contrats, signatures et échéances documentaires. |
| ERP-09 | Marketing | Campagnes, segmentation et communications commerciales avec consentement. |
| ERP-10 | Website | Site institutionnel, présentation des offres SaaS et formulaire prospect (facultatif). |

Les modules Subscriptions, Helpdesk, Documents, Sign et certaines capacités comptables dépendent de l'édition, de la version et des licences. Vérifier avant implémentation; prévoir des alternatives personnalisées si nécessaire.

### 6.2 Modules Odoo personnalisés

| Module technique proposé | Fonctionnalités |
|---|---|
| `logiflow_saas_manager` | Registre des tenants, référence Spring Boot, état, onboarding, activation, suspension, réactivation, clôture. |
| `logiflow_carrier_compliance` | Vérification documentaire, licences, assurances, coordonnées de règlement, approbation/refus, expiration et revue périodique. |
| `logiflow_plan_manager` | Plans, quotas, fonctionnalités, périodes d'essai, exceptions contractuelles, versionnement des droits. |
| `logiflow_marketplace_manager` | Validation de profils et offres, supervision des réservations, modération des avis, gestion des signalements et sanctions. |
| `logiflow_commission_manager` | Règles de commission par service, transporteur, pays et canal; dates d'effet, exceptions et ajustements. |
| `logiflow_settlement_manager` | Suivi des montants dus, versements PSP, rapprochement, litiges, remboursements et écarts. |
| `logiflow_support_connector` | Liaison tickets avec références de réservation/colis/tenant, synchronisation des réponses et SLA. |
| `logiflow_analytics` | MRR, churn, GMV, commissions, transporteurs actifs, volumes, qualité et incidents. |
| `logiflow_integration` | Appels API authentifiés, événements, file de synchronisation, retries, idempotence, journal des erreurs et réconciliation. |

### 6.3 Rôles internes et contrôles

- Super administrateur : configuration globale et délégation des droits.
- Commercial : prospects, contrats, abonnements; pas de validation de versement.
- Conformité : approbation des transporteurs et documents.
- Finance : factures, commissions, rapprochement et règlements; double validation pour actions sensibles.
- Support : tickets et accès minimal aux données nécessaires, sans accès global aux comptes.
- Auditeur : lecture des journaux et rapports.

### 6.4 Cycle de vie du transporteur

`DRAFT → UNDER_REVIEW → APPROVED → PROVISIONING → ACTIVE → SUSPENDED → CLOSED`

Le dossier est contrôlé dans Odoo. Après approbation et activation commerciale, Odoo demande à Spring Boot de provisionner le tenant. Spring Boot crée l'organisation et invite son administrateur. La publication des offres nécessite une validation distincte si la politique l'exige. En cas d'échec technique, le provisioning reste en attente et peut être relancé sans doublon. Une suspension bloque les nouvelles réservations selon la politique contractuelle, sans abandonner les colis en cours ni supprimer les données.

### 6.5 Abonnements et droits

Odoo est la source de vérité commerciale. Spring Boot conserve les droits techniques synchronisés : plan, dates, quotas, fonctionnalités et statut. Exemples de quotas : utilisateurs, véhicules, expéditions mensuelles, appels API, consommation IA. Les contrôles sont réalisés côté backend; masquer un bouton React ne suffit pas. Les renouvellements, impayés, délais de grâce et changements de plan suivent les règles contractuelles. Prévoir une réconciliation périodique et une politique de fonctionnement en cas d'indisponibilité Odoo.

## 7. Transport national et international

- National : collecte, livraison interurbaine, relais, retours, COD si autorisé, tarification locale.
- International : pays et devises multiples, adresses localisées, fuseaux horaires, corridors, modes routier/aérien/maritime, partenaires et segments successifs.
- Douane : description, quantité, valeur, devise, pays d'origine, code HS, documents commerciaux, restrictions, estimation des droits et responsable du paiement selon contrat. CN22/CN23 uniquement lorsque le régime postal applicable l'exige.
- Les marchandises réglementées nécessitent contrôles et autorisations adaptés; le système ne garantit pas le dédouanement.
- Chaque segment possède un opérateur, un mode, un départ, une arrivée, un statut et une preuve de transfert. Un transporteur partenaire ne voit que les données nécessaires à son segment.
- Les devis internationaux distinguent prix garanti et taxes/droits estimés; le taux de change et sa date sont conservés.

## 8. Workflows et règles métier transverses

### 8.1 Réservation et expédition

1. Le client renseigne son colis et les adresses.
2. Le moteur filtre les transporteurs actifs, autorisés, compatibles et disponibles.
3. Le client choisit un devis versionné et non expiré.
4. Le système crée une réservation et initie le paiement selon les conditions.
5. Le transporteur confirme; en cas de refus, annulation de l'autorisation ou remboursement selon le paiement.
6. Les colis et étiquettes sont créés, puis les missions et segments planifiés.
7. Les scans et événements alimentent le tracking; les anomalies déclenchent des alertes.
8. La livraison est prouvée; le règlement financier devient éligible selon contrat.
9. Le client peut évaluer ou ouvrir un litige.

### 8.2 États indépendants

| Entité | États proposés |
|---|---|
| Réservation | DRAFT, QUOTED, PENDING_PAYMENT, PENDING_ACCEPTANCE, CONFIRMED, REJECTED, CANCELLED |
| Expédition | CREATED, READY_FOR_PICKUP, PICKED_UP, IN_TRANSIT, CUSTOMS_HOLD, OUT_FOR_DELIVERY, DELIVERED, DELIVERY_FAILED, RETURNING, RETURNED, LOST, CANCELLED |
| Segment | PLANNED, ASSIGNED, STARTED, HANDED_OVER, COMPLETED, FAILED |
| Paiement | PENDING, AUTHORIZED, CAPTURED, FAILED, PARTIALLY_REFUNDED, REFUNDED, DISPUTED |
| Règlement | PENDING, ELIGIBLE, ON_HOLD, PROCESSING, PAID, FAILED, RECONCILED |
| Ticket | OPEN, IN_PROGRESS, WAITING_CUSTOMER, ESCALATED, RESOLVED, CLOSED |

Les transitions sont validées côté serveur. La facturation n'est pas un statut de transport. Les événements tardifs ne doivent pas faire régresser arbitrairement un état final.

### 8.3 Tarification et finance

Prix = tarif de base + suppléments + options + taxes applicables - remises. Le poids taxable peut être le maximum entre poids réel et volumétrique selon la grille du transporteur. Utiliser des décimaux et une devise explicite. Conserver un snapshot du devis et de la commission à la réservation.

Exemple fictif : 200 MAD de transport, commission 10 %, soit 20 MAD pour LogiFlow et 180 MAD bruts pour le transporteur, avant taxes, frais et ajustements. Les remboursements et litiges peuvent modifier ces montants.

Un prestataire de paiement autorisé et compatible marketplace assure les encaissements et versements. Odoo comptabilise et rapproche les opérations; il ne remplace pas le PSP. Déterminer contractuellement le vendeur, l'émetteur des factures, la responsabilité fiscale et les règles de détention des fonds avant lancement.

## 9. Assistance intelligente

| Agent | Capacités |
|---|---|
| Recommandation | Comparer les offres réelles selon budget, délai et contraintes. |
| Tracking | Consulter les événements autorisés et expliquer le statut. |
| Support | FAQ/RAG, diagnostic, création et suivi de tickets Odoo. |
| Abonnement | Consulter plan, quotas et factures autorisées. |
| Dispatch | Proposer une affectation ou tournée via moteur déterministe. |
| Douane | Aider à préparer les documents sans garantir la conformité. |
| Analytics | Expliquer les indicateurs à partir des données autorisées. |

Les agents utilisent des API contrôlées, jamais un accès libre aux bases. Toute annulation, modification financière, affectation sensible ou action irréversible exige les permissions et confirmations appropriées. Journaliser les appels outils, protéger les données personnelles, traiter les documents externes comme non fiables et permettre le transfert vers un humain.

## 10. Architecture et intégrations

```mermaid
flowchart TD
    C[Marketplace React] --> B[Spring Boot]
    T[Business React] --> B
    D[Driver React Native] --> B
    B --> DB[(PostgreSQL / PostGIS)]
    B --> R[Redis / RabbitMQ]
    B <--> O[Odoo Super Admin]
    O --> OD[(Odoo PostgreSQL)]
    B <--> P[Prestataire de paiement]
    B <--> A[AI Service]
    B <--> E[Transporteurs et e-commerce]
```

Commencer par un monolithe modulaire Spring Boot. Modules : identity, tenant, customer, carrier, marketplace, pricing, booking, shipment, parcel, transport-leg, fleet, driver, dispatch, tracking, customs, payment, commission, settlement, review, subscription, notification, support, odoo-integration.

### Contrats d'intégration proposés

| Direction | Opération |
|---|---|
| Odoo → Spring Boot | POST /internal/tenants : provisioning idempotent |
| Odoo → Spring Boot | PUT /internal/tenants/{id}/entitlements : droits versionnés |
| Odoo → Spring Boot | POST /internal/tenants/{id}/suspend ou /activate |
| Odoo → Spring Boot | GET /internal/tenants/{id}/usage et GET /internal/analytics |
| Spring Boot → Odoo | Création/consultation ticket, demande de changement d'offre, consultation factures |
| Spring Boot → Odoo | Transmission des transactions et commissions à comptabiliser |
| PSP → Spring Boot | Webhooks signés de paiement, remboursement, litige et versement |
| Spring Boot → partenaires | Webhooks signés de tracking et réservation |

Événements proposés : `CarrierApproved`, `TenantProvisioned`, `SubscriptionChanged`, `EntitlementsUpdated`, `BookingConfirmed`, `ShipmentDelivered`, `DeliveryFailed`, `PaymentCaptured`, `RefundCompleted`, `CommissionCalculated`, `SettlementReconciled`, `SupportTicketCreated`.

Utiliser authentification interservices, identifiants de corrélation, versionnement, retries avec backoff, DLQ, outbox transactionnelle, déduplication et rapprochement périodique. Ne jamais écrire directement dans la base Odoo depuis Spring Boot. Choisir les API Odoo compatibles avec la version et le mode d'hébergement retenus.

## 11. Données, sécurité et exigences non fonctionnelles

- Comptes clients globaux; utilisateurs transporteurs associés à une ou plusieurs organisations avec contexte explicite.
- Données publiques : catalogue, zones, offres publiées. Données privées : flotte, employés, tarifs internes. Données partagées : réservation et segments accessibles uniquement aux parties autorisées.
- PostgreSQL avec tenant_id et RLS lorsque pertinent; autorisation au niveau objet pour transactions inter-tenants. Tests systématiques d'isolation.
- RBAC, OAuth2/OIDC, MFA administrateurs, chiffrement TLS, secrets hors code, rate limiting, audit, protection contre accès indirect aux objets.
- Minimisation des données, durée de conservation configurable, export/suppression selon obligations légales, accès GPS limité aux missions et finalités légitimes.
- Documents en stockage objet privé, liens temporaires, contrôle des types et analyse des fichiers.
- Montants en décimaux, dates UTC et affichage local, traductions français/arabe/anglais envisagées, support RTL.
- Pagination, cache des offres avec invalidation, index géographiques, traitement asynchrone, observabilité, sauvegardes et tests de restauration.
- Déploiement Docker; Kubernetes, Terraform et CI/CD lorsque nécessaires. Objectifs SLA, RPO/RTO et performance à définir selon volumes réels.

## 12. Modèle métier principal

Entités : User, Customer, CustomerOrganization, Tenant, Carrier, Employee, Driver, Vehicle, Agency, Hub, CoverageZone, ServiceOffer, RateCard, Quote, Booking, Shipment, Parcel, TransportLeg, Mission, DriverAssignment, TrackingEvent, ProofOfDelivery, CustomsDocument, Payment, Refund, Commission, Settlement, Review, SupportTicketReference, SubscriptionEntitlement, UsageCounter, AuditEvent.

Relations clés : un client peut réserver chez plusieurs transporteurs; un transporteur possède plusieurs offres et ressources; une réservation contient une ou plusieurs expéditions; une expédition contient des colis et segments; chaque segment possède un opérateur; les paiements, remboursements et commissions sont rattachés à la réservation; les identifiants Odoo relient les objets commerciaux sans partager les bases.

## 13. Roadmap et critères d'acceptation

| Phase | Périmètre | Critère de validation |
|---|---|---|
| 1 — Fondations | Auth, tenants, rôles, onboarding Odoo minimal | Deux transporteurs isolés et un client global peuvent se connecter. |
| 2 — Marketplace nationale | Offres, devis, réservation, paiement sandbox | Un client compare et réserve une offre compatible. |
| 3 — Opérations | Dashboard, flotte, missions, mobile, scans | Un colis est collecté puis livré avec preuve et tracking. |
| 4 — ERP et finance | Abonnements, quotas, commissions, tickets | Un changement de plan Odoo est appliqué sans doublon; une transaction est rapprochée. |
| 5 — IA et intégrations | Assistant support/tracking, API e-commerce | L'assistant répond avec données autorisées et crée un ticket. |
| 6 — International | Segments, devises, partenaires, douane | Une expédition multi-segments est suivie de bout en bout en environnement de test. |

### Tests métier indispensables

- Un transporteur ne peut accéder aux véhicules ni aux commandes privées d'un concurrent.
- Un client ne peut consulter le colis d'un autre client sans autorisation explicite.
- Une offre expirée ou incompatible ne peut être réservée.
- Deux réservations concurrentes ne dépassent pas une capacité réservée.
- Un webhook dupliqué ne crée ni double paiement, ni double facture, ni double tenant.
- Un quota atteint est bloqué côté serveur.
- Une suspension préserve la gestion des expéditions déjà engagées selon politique.
- Un scan hors connexion rejoué ne duplique pas l'événement.
- Un remboursement ajuste les commissions et le rapprochement.
- Une panne Odoo n'interrompt pas les opérations logistiques déjà autorisées selon politique de continuité.

## 14. Décisions ouvertes avant mise en production

Version/édition Odoo et licences; pays de lancement; type de marchandises accepté; prestataire de paiement et disponibilité locale; responsabilité contractuelle de LogiFlow; fiscalité; politique de remboursement, assurance et COD; obligations de protection des données et géolocalisation; contrats transporteurs et partenaires internationaux; règles de commission et de suspension; objectifs de disponibilité; budget et équipe.

**Recommandation de périmètre :** lancer un MVP national au Maroc avec colis standards, transporteurs vérifiés, réservation, suivi, preuve de livraison et Odoo pour abonnements/support. Préparer l'international dans le modèle de données, sans promettre une couverture réelle avant validation des partenaires et obligations réglementaires.
