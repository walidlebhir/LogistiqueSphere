# 08 — Chauffeur / livreur

**Application :** Driver (React Native, Android prioritaire)
**Rôle technique :** `employee.role = DRIVER` + fiche `driver`
**Modules backend :** `driver`, `dispatch`, `tracking`, `parcel`, `shipment`, `incident`, `payment` (COD)
**Fonctions couvertes :** DRV-01 à DRV-13

---

## 1. Rôle

Exécute les missions affectées : collecte chez l'expéditeur, transferts entre sites, livraison au destinataire, retours. Chaque étape est **prouvée par un scan** et transmise au backend, même sans réseau. Il ne voit que **ses** missions.

## 2. Journée type

```mermaid
sequenceDiagram
    actor Ch as Chauffeur
    participant App as App Driver
    participant BE as Backend
    Ch->>App: Début de service (véhicule)
    App->>BE: availability = AVAILABLE
    BE-->>App: Missions du jour (ordre des arrêts)
    Ch->>App: Accepte les missions
    loop Chaque arrêt de collecte
        Ch->>App: Scan colis + photo
        App->>BE: SCAN_PICKUP (idempotency_key)
    end
    Ch->>App: Arrivée hub : scan déchargement
    Ch->>App: Chargement tournée : scan
    loop Chaque arrêt de livraison
        Ch->>App: Scan + OTP / signature / photo
        App->>BE: DELIVERED + POD (+ COD)
    end
    Ch->>App: Remise COD à l'agence
    Ch->>App: Fin de service
```

## 3. User stories

### 3.1 Accès et service

**US-DRV-01 — Activer mon compte**
- CA1 : Le transporteur m'invite (SMS/email) ; je crée mon mot de passe ou me connecte par OTP téléphone.
- CA2 : Session sécurisée (jeton court + refresh, verrouillage biométrique de l'app optionnel).
- CA3 : Si je travaille pour plusieurs transporteurs, je choisis le contexte au démarrage du service.

**US-DRV-02 — Début / fin de service**
- CA1 : Au début, je confirme le véhicule (scan de la plaque ou sélection) ; `driver.availability = AVAILABLE`, `current_vehicle_id` renseigné.
- CA2 : Check-list véhicule optionnelle (pneus, feux, carburant) ; un défaut bloquant crée un incident `BREAKDOWN`.
- CA3 : Fin de service impossible tant qu'une mission est `IN_PROGRESS` ou que le COD n'est pas remis (avertissement, dérogation dispatcher).

### 3.2 Missions

**US-DRV-03 — Voir mes missions**
- CA1 : Liste du jour dans l'ordre de tournée : type, adresse, créneau, nombre de colis, priorité (express), COD à encaisser, instructions.
- CA2 : J'accepte ou refuse (motif) si l'acceptation est activée.
- CA3 : Notification push à chaque nouvelle mission, modification ou annulation.

**US-DRV-04 — Naviguer**
- CA1 : Bouton d'ouverture dans l'app GPS du téléphone ; contact du client (appel masqué si disponible).
- CA2 : Les données personnelles du client ne sont visibles que pendant la mission (RG-TR-63).

### 3.3 Collecte

**US-DRV-05 — Collecter les colis**
- CA1 : Je scanne chaque colis ; l'app vérifie qu'il appartient à la mission et compte les colis attendus/scannés.
- CA2 : Contrôle d'état : OK / endommagé (photo obligatoire) / colis manquant / poids visiblement différent.
- CA3 : Preuve de récupération : signature ou photo de l'expéditeur.
- CA4 : Événement `SCAN_PICKUP` → colis `PICKED_UP`, mission PICKUP `COMPLETED` quand tous les colis sont scannés ou les manquants justifiés.
- CA5 : Expéditeur absent → échec de collecte avec motif ; le dispatcher replanifie.

### 3.4 Transit

**US-DRV-06 — Charger, décharger, transférer**
- CA1 : Scan de chargement (`SCAN_LOAD`) au départ d'un site, de déchargement (`SCAN_UNLOAD`) à l'arrivée.
- CA2 : Remise à un partenaire : scan + signature/photo du représentant partenaire → `HANDOVER`, segment `HANDED_OVER`, preuve stockée (`handover_proof_url`).

**US-DRV-07 — Transmettre ma position**
- CA1 : GPS envoyé uniquement entre le début de la première mission et la fin de la dernière ; fréquence configurable (ex. 30 s en mouvement, 5 min à l'arrêt).
- CA2 : Un indicateur permanent m'informe que la position est partagée.

### 3.5 Livraison

**US-DRV-08 — Livrer**
- CA1 : Départ en tournée : chaque colis passe `OUT_FOR_DELIVERY`, le destinataire est notifié (et reçoit l'OTP si requis).
- CA2 : Sur place : scan du colis, puis preuve selon les règles de l'offre :
  | Méthode | Condition |
  |---|---|
  | OTP | Obligatoire si COD ou valeur déclarée > seuil |
  | Signature + nom | Par défaut |
  | Photo | Dépôt autorisé (boîte, voisin désigné) |
- CA3 : COD : je saisis le montant reçu ; il doit être égal au montant attendu (sinon livraison refusée ou validation dispatcher).
- CA4 : `proof_of_delivery` créé avec position GPS et heure ; expédition `DELIVERED`.

**US-DRV-09 — Déclarer un échec de livraison**
- CA1 : Motifs normalisés : `ABSENT`, `WRONG_ADDRESS`, `REFUSED`, `ACCESS_DENIED`, `COD_UNAVAILABLE`, `DAMAGED`, `OTHER`.
- CA2 : Photo du lieu obligatoire pour `ABSENT` ; un appel au destinataire doit être tenté (journal d'appel) `[À CLARIFIER]`.
- CA3 : Expédition `DELIVERY_FAILED` ; la décision (nouvelle tentative / relais / retour) revient au dispatcher ; le colis revient au site en fin de tournée (scan).

### 3.6 Argent et incidents

**US-DRV-10 — Gérer le COD**
- CA1 : Récapitulatif temps réel : montant encaissé, nombre de livraisons COD.
- CA2 : Reçu numérique envoyé au destinataire.
- CA3 : Remise à l'agence : l'agent valide le montant (voir US-AGT-10).

**US-DRV-11 — Déclarer un incident**
- CA1 : Panne, accident, colis endommagé, retard, agression/vol ; photos, position, description.
- CA2 : Alerte immédiate au dispatcher ; pour panne/accident, le véhicule passe `OUT_OF_SERVICE` et les missions restantes sont à réaffecter.

### 3.7 Mode hors connexion

**US-DRV-12 — Travailler sans réseau**
- CA1 : Les missions du jour, les colis attendus et les règles de preuve sont téléchargés au début du service.
- CA2 : Scans, POD, photos et COD sont stockés dans une **file locale chiffrée** avec `idempotency_key` (UUID généré sur le téléphone) et `occurred_at` (heure du téléphone, corrigée par l'écart serveur connu).
- CA3 : Un badge indique le nombre d'éléments non synchronisés ; synchronisation automatique au retour du réseau, dans l'ordre.
- CA4 : Rejouer un événement déjà reçu ne crée pas de doublon (`UQ idempotency_key`).
- CA5 : Conflit (mission annulée ou réaffectée pendant la coupure) : l'événement est conservé dans l'historique, le chauffeur est averti et le dispatcher alerté.
- CA6 : L'OTP est vérifié hors ligne via un hash fourni à l'avance `[À CLARIFIER : sécurité]`.

**US-DRV-13 — Historique**
- CA1 : Missions des 30 derniers jours, nombre de livraisons, COD remis.

## 4. Règles de gestion

| ID | Règle |
|---|---|
| RG-DRV-01 | Un chauffeur ne voit et n'agit que sur les missions dont il a une affectation `ACCEPTED`. |
| RG-DRV-02 | Un scan de colis n'appartenant pas à la mission est refusé (sauf ajout validé par le dispatcher). |
| RG-DRV-03 | Un chauffeur avec permis expiré ne peut pas démarrer de service. |
| RG-DRV-04 | Une POD ne peut pas être créée à plus de 500 m de l'adresse de livraison sans justification `[À CLARIFIER : seuil]`. |
| RG-DRV-05 | Les photos sont compressées, horodatées et envoyées en stockage privé ; jamais conservées dans la galerie du téléphone. |
| RG-DRV-06 | Déconnexion à distance possible par l'admin (téléphone perdu) ; la file locale non synchronisée est alors signalée. |

## 5. Événements

`DriverOnDuty`, `AssignmentAccepted`, `ParcelPickedUp`, `ParcelLoaded`, `ParcelHandedOver`, `OutForDelivery`, `ShipmentDelivered`, `DeliveryFailed`, `CodCollected`, `IncidentReported`, `GpsPosition`.

## 6. Questions ouvertes

- `[À CLARIFIER]` Vérification OTP hors ligne.
- `[À CLARIFIER]` Chauffeurs indépendants (auto-entrepreneurs) multi-transporteurs.
