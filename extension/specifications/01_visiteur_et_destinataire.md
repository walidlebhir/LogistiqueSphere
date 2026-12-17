# 01 — Visiteur et destinataire invité

**Application :** Marketplace (React, web responsive)
**Modules backend :** `marketplace`, `pricing`, `tracking`, `identity`
**Authentification :** aucune (visiteur) ; jeton de suivi signé (destinataire)

---

## Partie A — Visiteur anonyme

### A.1 Rôle

Personne non connectée qui découvre LogiFlow, compare des transporteurs et simule un prix avant de créer un compte.

### A.2 Objectifs

- Comprendre rapidement qui peut transporter son colis, à quel prix et en combien de temps.
- Consulter les profils et avis des transporteurs.
- Suivre un colis à partir d'un numéro de suivi public.

### A.3 User stories

**US-VIS-01 — Rechercher une offre sans compte**
En tant que visiteur, je veux saisir origine, destination, poids et dimensions pour voir les offres disponibles.
- CA1 : Étant donné une recherche Casablanca → Rabat, 3 kg, 30×20×15 cm, quand je lance la recherche, alors je vois uniquement les offres `PUBLISHED` de transporteurs `ACTIVE` dont la zone couvre l'origine et la destination et dont les limites (poids, longueur) sont compatibles.
- CA2 : Les prix sont affichés TTC avec devise et mention « estimation, prix garanti à la réservation ».
- CA3 : Aucun devis n'est enregistré en base pour un visiteur (calcul à la volée, non persisté).

**US-VIS-02 — Comparer et filtrer**
- CA1 : Tri par prix, délai, note ; filtres : collecte à domicile, dépôt relais, COD, mode de transport, note minimale.
- CA2 : Chaque carte d'offre affiche : transporteur, logo, prix, délai min–max, mode de remise, note moyenne et nombre d'avis.

**US-VIS-03 — Consulter un profil transporteur**
- CA1 : Le profil public montre description, zones, services, horaires, conditions générales, avis approuvés.
- CA2 : Aucune donnée privée (flotte, employés, tarifs internes) n'est exposée.

**US-VIS-04 — Passer à la réservation**
- CA1 : Quand je clique « Réserver », je suis invité à créer un compte ou me connecter ; mes critères de recherche sont conservés et restaurés après connexion.

**US-VIS-05 — Suivi public par numéro**
- CA1 : Avec un numéro de suivi valide, je vois uniquement : statut courant, ville de la dernière étape, date estimée de livraison.
- CA2 : Pas d'adresse complète, nom ni téléphone. Pour plus de détails, il faut le lien destinataire ou un compte.
- CA3 : Limitation de débit (ex. 20 recherches/min/IP) contre l'énumération des numéros.

### A.4 Règles de gestion

| ID | Règle |
|---|---|
| RG-VIS-01 | Un transporteur `SUSPENDED`, `CLOSED` ou `marketplace_status ≠ PUBLISHED` n'apparaît jamais dans les résultats. |
| RG-VIS-02 | Une zone marquée `excluded = true` retire l'offre même si une zone plus large la couvre. |
| RG-VIS-03 | Seules les grilles dont `valid_from ≤ date d'expédition ≤ valid_to` sont utilisées. |
| RG-VIS-04 | Les offres sponsorisées sont signalées comme telles. |
| RG-VIS-05 | Les résultats sont mis en cache (clé = critères arrondis) et invalidés à toute modification d'offre/grille. |

---

## Partie B — Destinataire invité

### B.1 Rôle

Personne qui reçoit un colis sans forcément avoir de compte LogiFlow. Elle reçoit un lien sécurisé par SMS/email (`guest_tracking_token`).

### B.2 User stories

**US-DST-01 — Suivre ma livraison**
- CA1 : Le lien ouvre une page avec la timeline des événements autorisés, l'ETA, le transporteur, et la position du chauffeur **uniquement quand l'expédition est `OUT_FOR_DELIVERY`** et que le chauffeur est à proximité (option transporteur).
- CA2 : Le destinataire ne voit ni le prix, ni le mode de paiement, ni les autres expéditions de l'expéditeur.
- CA3 : Le lien expire 30 jours après le statut final `[À CLARIFIER]`.

**US-DST-02 — Donner des instructions de livraison**
- CA1 : Avant `OUT_FOR_DELIVERY`, je peux ajouter une instruction (code porte, étage, voisin) visible du chauffeur.
- CA2 : Si l'offre l'autorise, je peux reprogrammer à un autre créneau ou demander une livraison en point relais.

**US-DST-03 — Recevoir et confirmer avec OTP**
- CA1 : Un OTP à 6 chiffres est envoyé au destinataire quand l'expédition passe `OUT_FOR_DELIVERY` (si méthode POD = OTP).
- CA2 : L'OTP est valable jusqu'à la fin de la journée de tournée ; 5 tentatives maximum.

**US-DST-04 — Payer le COD**
- CA1 : Le montant COD est affiché sur le lien ; paiement en espèces au chauffeur ou par lien de paiement si proposé.

**US-DST-05 — Consulter la preuve de livraison**
- CA1 : Après `DELIVERED`, le destinataire voit date, heure et méthode de preuve (pas la photo de signature complète).

### B.3 Règles de gestion

| ID | Règle |
|---|---|
| RG-DST-01 | Le jeton est aléatoire (≥ 128 bits), unique par expédition, non devinable, révocable par l'expéditeur. |
| RG-DST-02 | Toute action du destinataire est enregistrée en `tracking_event` (`source = SYSTEM`) avec mention « destinataire ». |
| RG-DST-03 | Une reprogrammation n'est possible que si le dispatcher n'a pas encore figé la tournée du jour (après passage en `OUT_FOR_DELIVERY`, refus). |
| RG-DST-04 | Le destinataire peut créer un compte et rattacher le suivi à son compte ; il ne devient pas propriétaire de la réservation. |

### B.4 Entités utilisées

`service_offer`, `rate_card`, `coverage_zone`, `carrier`, `review` (lecture) ; `shipment`, `tracking_event`, `proof_of_delivery` (lecture filtrée).

### B.5 Questions ouvertes

- `[À CLARIFIER]` Afficher ou non la position GPS du chauffeur au destinataire (vie privée chauffeur).
- `[À CLARIFIER]` Durée de validité du lien invité.
