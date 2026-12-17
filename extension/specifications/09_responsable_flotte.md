# 09 — Responsable flotte

**Application :** Business (React)
**Rôle technique :** `employee.role = FLEET_MANAGER`
**Modules backend :** `fleet`, `driver`, `incident`, `reporting`
**Fonctions couvertes :** BUS-11, BUS-12, BUS-07 (capacité véhicule), BUS-25 (indicateurs flotte)

---

## 1. Rôle

Garantit que les **véhicules et chauffeurs sont disponibles, conformes et adaptés** aux missions : parc, documents, entretien, coûts, dossiers chauffeurs, compétences et alertes d'expiration.

## 2. Comment l'application gère la fonction « flotte »

```mermaid
stateDiagram-v2
    [*] --> AVAILABLE
    AVAILABLE --> IN_USE : service démarré / affectation acceptée
    IN_USE --> AVAILABLE : fin de service
    AVAILABLE --> MAINTENANCE : entretien planifié
    IN_USE --> OUT_OF_SERVICE : panne / accident
    MAINTENANCE --> AVAILABLE : entretien clôturé
    OUT_OF_SERVICE --> MAINTENANCE : réparation
    AVAILABLE --> OUT_OF_SERVICE : document expiré
```

## 3. User stories

### 3.1 Véhicules

**US-FLT-01 — Enregistrer un véhicule**
- CA1 : Immatriculation (unique dans le tenant), type (`MOTORBIKE`, `VAN`, `TRUCK`, `SEMI_TRAILER`), charge utile (kg), volume (m³), agence de rattachement, équipements (hayon, frigo).
- CA2 : Documents : carte grise, assurance (date d'expiration), visite technique (date d'expiration), avec fichiers.
- CA3 : Quota `VEHICLES` vérifié côté serveur.

**US-FLT-02 — Planifier l'entretien**
- CA1 : Entretien préventif par date ou kilométrage ; le véhicule passe `MAINTENANCE` à la date prévue et n'est plus proposé au dispatcher.
- CA2 : Impossible de planifier un entretien sur une période où le véhicule a des affectations acceptées (proposer une réaffectation).

**US-FLT-03 — Suivre les coûts**
- CA1 : Saisie des coûts (carburant, entretien, péages, réparation, assurance) par véhicule ; coût par km et par colis dans le reporting.

**US-FLT-04 — Alertes documentaires**
- CA1 : Alerte J-30 et J-7 avant expiration de l'assurance ou du contrôle technique.
- CA2 : À expiration : le véhicule passe `OUT_OF_SERVICE` automatiquement (traitement quotidien) et ne peut plus être affecté.

**US-FLT-05 — Gérer une panne**
- CA1 : Un incident `BREAKDOWN`/`ACCIDENT` déclaré par un chauffeur m'est notifié ; je mets à jour l'état, le coût et la date de remise en service.

### 3.2 Chauffeurs

**US-FLT-06 — Constituer le dossier chauffeur**
- CA1 : Lié à un employé `DRIVER` : numéro et catégorie de permis, date d'expiration, compétences (`skills` : fragile, ADR, frigorifique, international), documents.
- CA2 : Alerte J-30 avant expiration du permis ; à expiration, le chauffeur ne peut plus démarrer de service.

**US-FLT-07 — Attribuer un véhicule habituel**
- CA1 : `current_vehicle_id` par défaut, modifiable au début de service ; catégorie de permis compatible avec le type de véhicule (contrôle bloquant).

**US-FLT-08 — Disponibilités**
- CA1 : Congés, absences, horaires de travail ; un chauffeur absent n'est pas proposé au dispatcher.

### 3.3 Indicateurs

**US-FLT-09 — Tableau de bord flotte**
- CA1 : Taux d'utilisation par véhicule, km parcourus, pannes, coût/km, documents à renouveler, chauffeurs par compétence.

## 4. Règles de gestion

| ID | Règle |
|---|---|
| RG-FLT-01 | Un véhicule `MAINTENANCE` ou `OUT_OF_SERVICE` ne peut recevoir aucune affectation. |
| RG-FLT-02 | Compatibilité permis/véhicule : moto → A ; utilitaire ≤ 3,5 t → B ; camion → C ; semi-remorque → CE. |
| RG-FLT-03 | Un véhicule ne peut être supprimé s'il a un historique de missions : il est archivé (`OUT_OF_SERVICE` + archivé). |
| RG-FLT-04 | Les modifications de statut véhicule utilisent le verrou optimiste (`version`). |

## 5. Événements

`VehicleRegistered`, `VehicleStatusChanged`, `DocumentExpiring`, `DocumentExpired`, `DriverLicenseExpiring`.

## 6. Questions ouvertes

- `[À CLARIFIER]` Tables à ajouter : `vehicle_maintenance`, `vehicle_cost`, `driver_absence`, `document`.
- `[À CLARIFIER]` Suivi kilométrique : saisie manuelle ou calcul GPS.
