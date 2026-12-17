# 06 — Dispatcher (planificateur des opérations)

**Application :** Business (React)
**Rôle technique :** `employee.role = DISPATCHER` (périmètre : une ou plusieurs agences)
**Modules backend :** `transport-leg`, `dispatch`, `tracking`, `driver`, `fleet`, `shipment`, `incident`
**Fonctions couvertes :** BUS-13, BUS-14, BUS-16, BUS-19, BUS-20 (et décisions DRV-09)

---

## 1. Rôle

Transforme les expéditions confirmées en **travail terrain** : découpe en segments, crée les missions (collecte, transfert, livraison, retour), regroupe en tournées, affecte chauffeurs et véhicules, surveille l'exécution en temps réel et décide en cas d'échec ou d'incident.

## 2. Comment l'application gère la planification

```mermaid
flowchart TD
    S[Expédition CONFIRMED] --> L[Segments transport_leg<br/>PLANNED]
    L --> M1[Mission PICKUP]
    L --> M2[Mission TRANSFER<br/>agence → hub → hub]
    L --> M3[Mission DELIVERY]
    M1 & M2 & M3 --> T[Tournée du jour<br/>regroupement + ordre]
    T --> A[Affectation chauffeur + véhicule<br/>PROPOSED]
    A -->|chauffeur accepte| AC[ACCEPTED → mission ASSIGNED]
    AC --> X[Exécution terrain<br/>IN_PROGRESS → COMPLETED]
```

**Génération automatique des segments (proposition par défaut) :**

| Cas | Segments générés |
|---|---|
| Même ville, collecte domicile | 1 segment : adresse expéditeur → adresse destinataire (missions PICKUP + DELIVERY, éventuellement même tournée) |
| Interurbain national | Seg. 1 : expéditeur → hub origine (PICKUP) ; Seg. 2 : hub origine → hub destination (TRANSFER) ; Seg. 3 : hub destination → destinataire (DELIVERY) |
| Dépôt en agence | Seg. 1 commence à l'agence (pas de mission PICKUP) |
| International | Segments locaux + segment partenaire (`operator_tenant_id` ≠ tenant) — voir fichier 11 |

Le dispatcher peut modifier la proposition avant validation.

## 3. User stories

### 3.1 Planification

**US-DSP-01 — Voir le travail à planifier**
- CA1 : Tableau des expéditions `CREATED`/`READY_FOR_PICKUP` sans mission, des colis arrivés en hub à transférer, des livraisons du jour, des échecs à replanifier.
- CA2 : Filtres : date, agence, zone, offre (express en tête), statut.

**US-DSP-02 — Créer des missions**
- CA1 : Création de missions `PICKUP`, `TRANSFER`, `DELIVERY`, `RETURN` liées à un segment, avec date prévue et colis (`mission_parcel`).
- CA2 : Une mission TRANSFER peut regrouper des colis de plusieurs expéditions (manifeste hub → hub).
- CA3 : Un colis ne peut pas être dans deux missions actives du même type en même temps.

**US-DSP-03 — Construire les tournées**
- CA1 : Regroupement par zone et créneau ; ordre des arrêts (`route_order`) modifiable par glisser-déposer sur carte.
- CA2 : Si la fonctionnalité `route_optimization` est active, un **moteur déterministe** propose l'ordre optimal sous contraintes : capacité poids/volume du véhicule, créneaux clients, horaires du chauffeur. **Validation humaine obligatoire.**
- CA3 : Affichage du chargement cumulé vs capacité véhicule ; dépassement = blocage.

### 3.2 Affectation

**US-DSP-04 — Affecter un chauffeur et un véhicule**
- CA1 : Liste des chauffeurs `AVAILABLE` du périmètre, avec compétences (`skills`), véhicule courant, charge du jour.
- CA2 : Contrôles bloquants : permis valide et de catégorie compatible, véhicule `AVAILABLE` (pas `MAINTENANCE`/`OUT_OF_SERVICE`), assurance/contrôle technique non expirés, compétence requise (fragile, ADR, frigo), **pas de chevauchement** avec une autre affectation `ACCEPTED`.
- CA3 : L'affectation est créée `PROPOSED` ; si l'acceptation par le chauffeur est désactivée dans le tenant, elle passe directement `ACCEPTED`.
- CA4 : Réaffectation : l'ancienne affectation passe `REVOKED`, le chauffeur est notifié ; l'historique est conservé.
- CA5 : Affectation assistée : le système suggère le chauffeur le plus proche / le moins chargé ; le dispatcher confirme.

**US-DSP-05 — Gérer un refus d'affectation**
- CA1 : Si le chauffeur `DECLINED`, alerte au dispatcher et la mission revient en `PLANNED`.

### 3.3 Supervision temps réel

**US-DSP-06 — Carte des missions actives**
- CA1 : Positions GPS des chauffeurs en mission, statut de chaque arrêt, ETA recalculée.
- CA2 : Alerte retard quand l'ETA dépasse le créneau promis de plus de N minutes (paramètre tenant).
- CA3 : Alerte « chauffeur immobile » ou « pas de signal » au-delà d'un seuil.

**US-DSP-07 — Historique d'une expédition**
- CA1 : Tous les `tracking_event` (avec source, acteur, heure terrain et heure serveur), segments, missions, affectations, preuves.

### 3.4 Échecs, incidents et retours

**US-DSP-08 — Décider après un échec de livraison**
- CA1 : File des `DELIVERY_FAILED` avec motif (absent, adresse erronée, refus, accès impossible, COD non disponible), preuve (photo), commentaire.
- CA2 : Décisions possibles : **nouvelle tentative** (date) ; **livraison en point relais** ; **contacter le client** (ticket) ; **retour expéditeur** (`RETURNING` + mission `RETURN`).
- CA3 : Après N tentatives (paramètre offre, défaut 3), seule la décision « retour » ou « relais » est proposée.
- CA4 : Les frais de nouvelle tentative / retour sont calculés selon les CG et facturés au client si applicable `[À CLARIFIER]`.

**US-DSP-09 — Traiter un incident**
- CA1 : Incidents ouverts (perte, dommage, panne, accident, retard) avec preuves ; je peux escalader (`ESCALATED`) à l'admin ou résoudre (`RESOLVED`) avec commentaire.
- CA2 : Panne de véhicule pendant une tournée : je réaffecte les missions restantes à un autre chauffeur/véhicule ; les colis passent par un scan de transfert.
- CA3 : Perte confirmée : je propose `LOST` à l'admin (voir RG-TR-23).

**US-DSP-10 — Annuler une mission**
- CA1 : Une mission annulée (`CANCELLED`) libère colis et affectation ; motif obligatoire ; le chauffeur est notifié.

## 4. Règles de gestion

| ID | Règle |
|---|---|
| RG-DSP-01 | Une mission ne passe `ASSIGNED` qu'avec une affectation `ACCEPTED`. |
| RG-DSP-02 | Un chauffeur ne peut avoir deux affectations `ACCEPTED` qui se chevauchent dans le temps (index partiel + contrôle applicatif). |
| RG-DSP-03 | Le poids/volume total des colis d'une tournée ≤ capacité du véhicule. |
| RG-DSP-04 | Un segment passe `STARTED` au premier scan de sa première mission ; `COMPLETED` quand tous ses colis sont remis (scan arrivée hub, handover ou livraison). |
| RG-DSP-05 | Les modifications d'une mission `IN_PROGRESS` sont limitées à l'ajout/retrait d'arrêts non encore commencés. |
| RG-DSP-06 | Le dispatcher ne voit que les missions de son périmètre d'agences (sauf rôle ADMIN). |
| RG-DSP-07 | Une proposition IA ou d'optimisation n'est jamais appliquée sans validation humaine. |

## 5. Entités

`transport_leg`, `mission`, `mission_parcel`, `driver_assignment`, `driver`, `vehicle`, `tracking_event`, `incident`, `shipment`, `parcel`.

## 6. Événements

`MissionPlanned`, `DriverAssigned`, `AssignmentDeclined`, `MissionCancelled`, `DeliveryRescheduled`, `ReturnInitiated`, `IncidentEscalated`, `DelayAlertRaised`.

## 7. Questions ouvertes

- `[À CLARIFIER]` Nombre de tentatives de livraison par défaut.
- `[À CLARIFIER]` Acceptation obligatoire des missions par le chauffeur ou affectation directe.
- `[À CLARIFIER]` Moteur d'optimisation : interne (OR-Tools) ou service externe.
