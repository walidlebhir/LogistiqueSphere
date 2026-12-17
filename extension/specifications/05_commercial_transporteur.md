# 05 — Commercial transporteur

**Application :** Business (React)
**Rôle technique :** `employee.role = SALES`
**Modules backend :** `marketplace`, `pricing`, `carrier`, `booking`, `customer` (clients propres)
**Fonctions couvertes :** BUS-04, BUS-05, BUS-06, BUS-07, BUS-08, BUS-09, BUS-21

---

## 1. Rôle

Construit ce que le transporteur vend : zones de couverture, offres de service, grilles tarifaires, capacités. Traite la file des demandes marketplace (accepter / refuser), établit les devis manuels et gère les clients propres du transporteur (commandes directes hors marketplace).

## 2. Comment l'application gère la fonction « offre et tarification »

```mermaid
flowchart LR
    Z[Zones de couverture] --> O[Offre de service DRAFT]
    O --> G[Grilles tarifaires datées]
    G --> V[Soumission PENDING_VALIDATION]
    V -->|LogiFlow valide| P[PUBLISHED : visible marketplace]
    V -->|refus| O
    P -->|suspension| S[SUSPENDED]
```

## 3. User stories

### 3.1 Couverture

**US-COM-01 — Définir mes zones**
- CA1 : Création d'une zone par pays + région/ville, par liste de codes postaux, ou par polygone dessiné sur carte (`area`).
- CA2 : Une zone peut être marquée **exclue** (quartier non desservi, zone à risque) ; elle prime sur les zones incluses.
- CA3 : Corridors internationaux : couple (zone origine pays A, zone destination pays B) utilisable dans les grilles (si fonctionnalité `international` active).

### 3.2 Offres

**US-COM-02 — Créer une offre de service**
- CA1 : Champs : nom, type (`EXPRESS`, `STANDARD`, `PICKUP`, `RELAY`, `FREIGHT`, `SPECIALIZED`), mode (`ROAD`, `AIR`, `SEA`), portée (`NATIONAL`, `INTERNATIONAL`), poids max, longueur max, collecte à domicile, dépôt relais, COD autorisé (+ plafond), délai min/max en jours, mode d'acceptation, liste de marchandises refusées.
- CA2 : Statut initial `DRAFT` ; je soumets → `PENDING_VALIDATION`.
- CA3 : Une offre `SPECIALIZED` (frigorifique, ADR, hors gabarit) exige une autorisation justificative validée par la conformité.

**US-COM-03 — Suspendre / modifier une offre publiée**
- CA1 : Suspension immédiate (`SUSPENDED`) : retirée des résultats ; les réservations existantes continuent.
- CA2 : Une modification de caractéristiques (limites, délais) s'applique aux nouveaux devis seulement.

### 3.3 Tarification

**US-COM-04 — Créer une grille tarifaire**
- CA1 : Pour une offre : zone origine, zone destination, tranche de poids (de/à), devise, prix de base, prix/kg, minimum, diviseur volumétrique, suppléments (JSON : carburant %, zone éloignée, fragile, samedi, assurance %), dates d'effet.
- CA2 : Les tranches d'une même (offre, origine, destination, période) ne se chevauchent pas : sinon erreur bloquante.
- CA3 : Import / export Excel des grilles avec prévisualisation des différences.
- CA4 : Simulateur : je saisis un colis et vois le devis exact qu'obtiendrait un client.

**Algorithme de calcul du devis (référence) :**
```
poids_volumetrique = (L × l × h) / volumetric_divisor
poids_taxable      = max(poids_reel, poids_volumetrique)
base               = max(minimum_price, base_price + price_per_kg × poids_taxable)
supplements        = Σ suppléments applicables (montant fixe ou % de base)
options            = assurance + collecte + …
taxes              = TVA applicable sur (base + suppléments + options)
total              = base + supplements + options + taxes − remises
```

**US-COM-05 — Promotions**
- CA1 : Remise % ou montant, sur une offre/zone, avec dates et éventuellement code promo ; affichée sur le devis.

**US-COM-06 — Planifier un changement de tarif**
- CA1 : Nouvelle grille avec `valid_from` futur ; l'ancienne se termine la veille automatiquement.
- CA2 : Les devis déjà émis et non expirés gardent leur prix (snapshot).

### 3.4 Capacité

**US-COM-07 — Déclarer ma capacité**
- CA1 : Par offre et par jour : nombre max de réservations ou poids/volume max ; jours fériés et fermetures.
- CA2 : Créneaux de collecte disponibles (ex. 9h–12h, 14h–18h) avec capacité par créneau.
- CA3 : Deux réservations concurrentes ne peuvent pas dépasser la capacité (réservation atomique de la capacité au passage en `PENDING_ACCEPTANCE`).

### 3.5 File des demandes marketplace

**US-COM-08 — Traiter les demandes**
- CA1 : Liste des réservations `PENDING_ACCEPTANCE` triée par échéance SLA, avec compte à rebours.
- CA2 : Détail : colis, adresses, créneau, instructions, montant transporteur estimé (net de commission).
- CA3 : **Accepter** → `CONFIRMED`, création des `shipment`/`parcel`, numéros de suivi, étiquettes, capture du paiement, commission calculée.
- CA4 : **Refuser** → motif obligatoire (liste : zone non desservie, capacité, marchandise refusée, autre + texte) → `REJECTED`, annulation de l'autorisation ou remboursement.
- CA5 : Acceptation en lot possible.

**US-COM-09 — Établir un devis manuel**
- CA1 : Depuis une demande de devis complexe : je saisis le prix détaillé, la validité et les conditions ; le client est notifié.

### 3.6 Commandes directes et clients propres

**US-COM-10 — Gérer mes clients propres**
- CA1 : Carnet clients du transporteur (isolé par tenant) : entreprise, contacts, adresses, contrat, tarifs négociés.
- CA2 : Ces clients ne sont jamais visibles des autres transporteurs ni de LogiFlow (hors agrégats).

**US-COM-11 — Créer une commande directe**
- CA1 : Création d'une réservation `channel = DIRECT` pour un client propre, sans passer par la marketplace ; paiement hors plateforme ou COD.
- CA2 : Import en masse CSV.
- CA3 : Commission spécifique ou nulle selon contrat SaaS (`[À CLARIFIER]`) ; le quota `SHIPMENTS` s'applique.

## 4. Règles de gestion

| ID | Règle |
|---|---|
| RG-COM-01 | Une offre n'est publiable que si elle a au moins une grille valide aujourd'hui ou dans le futur et une zone de couverture. |
| RG-COM-02 | Une grille avec prix ≤ 0 ou minimum > prix max de tranche est refusée. |
| RG-COM-03 | La devise d'une grille nationale Maroc est MAD ; international : devise du contrat. |
| RG-COM-04 | La commission affichée au commercial est celle de la règle Odoo en vigueur, figée à l'acceptation. |
| RG-COM-05 | Le taux d'acceptation et le délai moyen de réponse sont des indicateurs de qualité visibles par LogiFlow. |

## 5. Événements

`ServiceOfferSubmitted`, `RateCardPublished`, `BookingAccepted` → `BookingConfirmed`, `BookingRejected`, `ManualQuoteIssued`.

## 6. Questions ouvertes

- `[À CLARIFIER]` Commission sur commandes directes.
- `[À CLARIFIER]` Validation LogiFlow obligatoire pour chaque changement de grille ou seulement pour les offres.
