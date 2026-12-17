# 07 — Agent d'agence, de point relais ou de hub

**Application :** Business (React, poste fixe + douchette / smartphone de scan)
**Rôle technique :** `employee.role = AGENT`, `agency_id` = son site
**Modules backend :** `parcel`, `shipment`, `tracking`, `booking` (commandes au guichet), `incident`, `customs` (documents)
**Fonctions couvertes :** BUS-09 (guichet), BUS-10, BUS-15, BUS-19, BUS-20, BUS-23 (remise COD)

---

## 1. Rôle

Gère le **flux physique** des colis dans un site : accueil des clients au guichet, réception des dépôts, pesée et contrôle, étiquetage, stockage temporaire, préparation des départs, réception des arrivées, remise aux destinataires (point relais) et réception des espèces COD remises par les chauffeurs. Il garantit la **chaîne de garde** : chaque entrée/sortie de colis est scannée.

## 2. Comment l'application gère la fonction « hub / agence »

```mermaid
flowchart LR
    IN1[Dépôt client au guichet] --> R[Scan réception<br/>SCAN_UNLOAD / SCAN_PICKUP]
    IN2[Arrivée camion<br/>manifeste entrant] --> R
    R --> C[Contrôle : pesée, état, étiquette]
    C -->|écart / dommage| I[Incident]
    C --> S[Stock : emplacement]
    S --> P[Préparation départ<br/>manifeste sortant]
    P --> O[Scan chargement SCAN_LOAD<br/>signature chauffeur]
    S --> RL[Retrait destinataire<br/>OTP → DELIVERED]
```

## 3. User stories

### 3.1 Guichet

**US-AGT-01 — Réceptionner un dépôt client (réservation marketplace)**
- CA1 : Je scanne l'étiquette (ou saisis la référence) ; le système affiche la réservation, le nombre de colis attendus, les dimensions déclarées.
- CA2 : Je pèse et mesure ; si l'écart dépasse le seuil (RG-CLI-02), le système calcule le complément et bloque le départ jusqu'au paiement.
- CA3 : Le scan crée `tracking_event SCAN_PICKUP` (source `HUB_SCAN`), colis et expédition passent `PICKED_UP`.
- CA4 : Je remets un reçu de dépôt (impression ou SMS).

**US-AGT-02 — Créer une expédition au guichet (commande directe)**
- CA1 : Saisie client (recherche dans clients propres ou création rapide), destinataire, colis, offre ; calcul du prix ; encaissement (espèces, TPE) ou COD.
- CA2 : Étiquettes imprimées immédiatement ; expédition directement `PICKED_UP`.

**US-AGT-03 — Imprimer / réimprimer les étiquettes**
- CA1 : Réimpression journalisée ; l'étiquette porte toujours le même code-barres (unique par colis).

### 3.2 Flux hub

**US-AGT-04 — Recevoir un camion (arrivée)**
- CA1 : Je sélectionne la mission TRANSFER entrante et scanne chaque colis ; le système compare au manifeste.
- CA2 : Colis manquants → incident `LOSS` provisoire ; colis en trop → alerte « colis non attendu ».
- CA3 : Chaque scan crée `SCAN_UNLOAD` avec le hub en position.

**US-AGT-05 — Stocker et localiser**
- CA1 : J'associe un colis à un emplacement (allée/étagère) `[À CLARIFIER : à modéliser]` ; inventaire du site consultable.
- CA2 : Alerte sur les colis présents depuis plus de N jours (« dormants »).

**US-AGT-06 — Regrouper / séparer**
- CA1 : Regroupement de colis dans un contenant (sac, palette) scanné comme une unité ; le scan du contenant propage l'événement aux colis contenus.
- CA2 : Séparation (dégroupage) à l'arrivée.

**US-AGT-07 — Préparer un départ**
- CA1 : Le système liste les colis à charger pour chaque mission TRANSFER/DELIVERY du jour.
- CA2 : Je scanne chaque colis chargé (`SCAN_LOAD`) ; manifeste sortant généré et signé par le chauffeur (signature sur écran).
- CA3 : Un colis non scanné ne peut pas être marqué comme chargé ; un colis scanné qui n'est pas dans la mission déclenche une alerte.

### 3.3 Point relais

**US-AGT-08 — Recevoir des colis à remettre**
- CA1 : À l'arrivée en point relais, le destinataire est notifié avec le code de retrait (OTP) et la date limite de retrait.

**US-AGT-09 — Remettre un colis au destinataire**
- CA1 : Le destinataire présente l'OTP (et pièce d'identité si l'offre l'exige) ; je saisis l'OTP, l'expédition passe `DELIVERED` avec POD méthode `OTP` (+ nom).
- CA2 : COD : j'encaisse le montant avant remise ; `cod_collected_amount` enregistré.
- CA3 : Colis non retiré à la date limite (défaut 7 jours) → proposé au dispatcher pour retour.

### 3.4 COD et caisse

**US-AGT-10 — Recevoir les espèces des chauffeurs**
- CA1 : En fin de tournée, je vois le montant COD attendu par chauffeur (somme des POD avec `cod_collected_amount`).
- CA2 : Je saisis le montant remis ; un écart crée une anomalie visible par le comptable ; reçu de remise signé.

### 3.5 Anomalies et douane

**US-AGT-11 — Déclarer un incident**
- CA1 : Colis endommagé, étiquette illisible, emballage ouvert, colis manquant ; photos obligatoires pour dommage.
- CA2 : L'incident est rattaché au colis/expédition et notifié au dispatcher.

**US-AGT-12 — Préparer les documents d'export (hub international)**
- CA1 : Vérification de la présence des documents douaniers (facture commerciale, CN22/CN23, liste de colisage) avant chargement d'un segment international ; absence = départ bloqué.

## 4. Règles de gestion

| ID | Règle |
|---|---|
| RG-AGT-01 | **Chaîne de garde** : tout changement de détenteur d'un colis (client → agent, agent → chauffeur, chauffeur → hub, hub → partenaire) est un scan horodaté avec acteur. |
| RG-AGT-02 | Un agent ne peut scanner que dans son site (`agency_id`) ; la position de l'événement est celle du site. |
| RG-AGT-03 | Un colis `DELIVERED`, `RETURNED` ou `LOST` scanné en hub génère une alerte (pas de changement d'état). |
| RG-AGT-04 | Une remise au destinataire sans OTP valide est impossible (sauf dérogation ADMIN journalisée). |
| RG-AGT-05 | Le stock temps réel d'un site = colis dont le dernier scan est une entrée dans ce site. |

## 5. Événements

`ParcelReceivedAtSite`, `ParcelWeighed`, `WeightDiscrepancyDetected`, `ManifestClosed`, `ParcelLoaded`, `ParcelPickedUpAtRelay`, `CodCashHandedOver`.

## 6. Questions ouvertes

- `[À CLARIFIER]` Gestion des emplacements de stockage (nouvelle table).
- `[À CLARIFIER]` Points relais tiers (commerçants partenaires) : rôle AGENT restreint ou acteur dédié.
