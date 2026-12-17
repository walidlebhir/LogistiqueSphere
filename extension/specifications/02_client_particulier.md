# 02 — Client particulier (B2C)

**Application :** Marketplace (React)
**Rôle technique :** `customer.type = INDIVIDUAL`
**Modules backend :** `identity`, `customer`, `marketplace`, `pricing`, `booking`, `shipment`, `parcel`, `payment`, `tracking`, `review`, `support`, `notification`
**Fonctions couvertes :** CLI-01 à CLI-20, CLI-22

---

## 1. Rôle

Personne physique qui envoie un ou plusieurs colis via un transporteur choisi sur la marketplace. Elle paie en ligne (ou à la livraison si autorisé), suit son envoi, peut annuler, réclamer, demander un retour et évaluer le transporteur.

## 2. Données accessibles

- **Lecture/écriture :** son profil, ses adresses, ses réservations, expéditions, colis, paiements, remboursements, tickets, avis.
- **Lecture :** catalogue public, profils transporteurs, avis approuvés.
- **Interdit :** réservations d'autres clients, données internes du transporteur (chauffeur au-delà du prénom, véhicule, autres missions).

## 3. Parcours principal

```mermaid
flowchart LR
    A[Inscription] --> B[Recherche]
    B --> C[Comparaison]
    C --> D[Devis]
    D --> E[Réservation]
    E --> F[Paiement]
    F --> G[Attente acceptation]
    G --> H[Étiquette / remise du colis]
    H --> I[Suivi]
    I --> J[Livraison]
    J --> K[Avis ou réclamation]
```

## 4. User stories et critères d'acceptation

### 4.1 Compte

**US-CLI-01 — S'inscrire**
- CA1 : Inscription par email + mot de passe (≥ 10 caractères, vérifié contre les mots de passe compromis) + téléphone.
- CA2 : Un lien de vérification email et un OTP SMS sont envoyés ; tant que l'email **et** le téléphone ne sont pas vérifiés, la réservation est bloquée.
- CA3 : Consentements CGU (obligatoire) et marketing (facultatif, `marketing_consent`) enregistrés avec horodatage.

**US-CLI-02 — Se connecter et récupérer mon compte**
- CA1 : Connexion email/téléphone + mot de passe ; MFA optionnelle (TOTP ou SMS).
- CA2 : Après 5 échecs, compte `LOCKED` 15 minutes.
- CA3 : Réinitialisation par lien unique valable 30 minutes.

**US-CLI-03 — Gérer mon profil et mes adresses**
- CA1 : Je peux enregistrer des adresses favorites avec libellé (« Maison », « Bureau »), contact, téléphone, géolocalisation sur carte.
- CA2 : Une adresse utilisée par une réservation en cours n'est pas modifiable rétroactivement (la réservation garde sa copie).

### 4.2 Recherche, devis et réservation

**US-CLI-04 — Rechercher et comparer**
Identique à US-VIS-01/02, avec pré-remplissage depuis mes adresses favorites et mon historique.

**US-CLI-05 — Obtenir un devis détaillé**
- CA1 : Le devis affiche : poids réel, poids volumétrique, poids taxable, prix de base, suppléments (carburant, zone éloignée, fragile…), options (assurance, collecte à domicile), taxes, remises, **total**, devise, date de validité.
- CA2 : Le devis est enregistré (`quote`, `quote_version = 1`) et valable par défaut 24 h `[À CLARIFIER]`.
- CA3 : Si je modifie poids ou dimensions, une nouvelle version de devis est créée ; l'ancienne reste consultable.

**US-CLI-06 — Demander un devis manuel (fret complexe)**
- CA1 : Si la marchandise dépasse les limites standard ou est spécifique (palette, encombrant), je peux soumettre une demande avec description et photos.
- CA2 : Le commercial du transporteur répond par un devis `is_manual = true` ; je reçois une notification et peux réserver tant qu'il est valide.

**US-CLI-07 — Réserver**
- CA1 : Je renseigne expéditeur, destinataire, mode de remise (`HOME_PICKUP`, `AGENCY_DROPOFF`, `RELAY_DROPOFF` selon l'offre), créneau de collecte, instructions.
- CA2 : J'ajoute 1 à N colis avec poids, dimensions, description du contenu, valeur déclarée, fragile oui/non.
- CA3 : J'accepte les conditions générales du transporteur (version horodatée).
- CA4 : La réservation passe `DRAFT → QUOTED → PENDING_PAYMENT` ; une référence lisible est générée (ex. `LF-2026-000123`).
- CA5 : Si le devis a expiré entre-temps, la validation est refusée et un nouveau devis est proposé.

**US-CLI-08 — Payer**
- CA1 : Paiement carte / portefeuille via le PSP ; je suis redirigé ou une fenêtre sécurisée s'ouvre (3-D Secure).
- CA2 : En cas d'échec, je peux réessayer (`attempt_number` incrémenté) ; après 3 échecs ou 30 min, la réservation passe `CANCELLED`.
- CA3 : Si l'offre propose le COD, je peux choisir « paiement à la livraison » ; la réservation passe directement `PENDING_ACCEPTANCE`.
- CA4 : L'autorisation réussie fait passer la réservation en `PENDING_ACCEPTANCE` et je vois « En attente de confirmation du transporteur (sous X h) ».

**US-CLI-09 — Être informé de la décision du transporteur**
- CA1 : Acceptation : notification, réservation `CONFIRMED`, étiquette(s) disponible(s), paiement capturé.
- CA2 : Refus : notification avec motif, autorisation annulée (aucun débit) ou remboursement intégral, suggestions d'offres alternatives.

### 4.3 Documents et remise du colis

**US-CLI-10 — Télécharger mes documents**
- CA1 : Étiquette PDF par colis (QR + code-barres + numéro de suivi), reçu de paiement, bordereau d'expédition.
- CA2 : La facture est émise par le vendeur contractuel (transporteur ou LogiFlow) `[À CLARIFIER]`.

**US-CLI-11 — Remettre mon colis**
- CA1 : Collecte à domicile : je vois le créneau et je suis notifié quand le chauffeur est en route.
- CA2 : Dépôt agence/relais : je vois l'adresse et les horaires du point ; l'agent scanne mon étiquette et l'expédition passe `PICKED_UP`.

### 4.4 Suivi et livraison

**US-CLI-12 — Suivre mon expédition**
- CA1 : Timeline des événements (date/heure locale, lieu, description), statut courant, ETA, preuve de livraison.
- CA2 : Dernière position autorisée seulement quand le statut est `OUT_FOR_DELIVERY` `[À CLARIFIER]`.
- CA3 : Pour une réservation multi-colis, statut par colis.

**US-CLI-13 — Gérer mes notifications**
- CA1 : Je choisis les canaux (email, SMS, push) pour : collecte, retard, livraison, incident. Les messages transactionnels obligatoires restent actifs.

**US-CLI-14 — Modifier ou annuler**
| Statut | Modification | Annulation | Remboursement |
|---|---|---|---|
| QUOTED, PENDING_PAYMENT | Libre | Libre | Aucun débit |
| PENDING_ACCEPTANCE | Annulation seulement | Libre | Annulation de l'autorisation |
| CONFIRMED, shipment CREATED / READY_FOR_PICKUP | Créneau, instructions, destinataire (avant collecte) | Oui, frais selon CG du transporteur | Total − frais d'annulation |
| PICKED_UP et après | Non (réclamation ou retour) | Non | — |
- CA1 : Toute modification affectant le prix (poids, destination) génère un nouveau devis et un complément de paiement ou un remboursement partiel.

**US-CLI-15 — Recevoir la preuve de livraison**
- CA1 : Après `DELIVERED`, je consulte nom du réceptionnaire, méthode (signature/OTP/photo), date/heure.

### 4.5 Après livraison

**US-CLI-16 — Réclamer**
- CA1 : Catégories : perdu, endommagé, retard, paiement, autre. Pièces jointes (photos, factures).
- CA2 : Un ticket est créé dans Odoo Helpdesk (`support_ticket_reference`) lié à la réservation/expédition/colis ; je suis le statut et j'échange des messages.
- CA3 : « Perdu » n'est ouvrable que si l'expédition est en transit depuis plus que le délai max de l'offre + 2 jours.
- CA4 : « Endommagé » doit être déclaré dans les 48 h suivant la livraison `[À CLARIFIER]`.

**US-CLI-17 — Demander un retour**
- CA1 : Depuis une expédition `DELIVERED`, je demande un retour ; un devis de retour est calculé (même transporteur par défaut).
- CA2 : Une expédition inverse est créée (`return_of_shipment_id`) avec sa propre étiquette et son suivi.

**US-CLI-18 — Évaluer le transporteur**
- CA1 : Un seul avis par réservation, uniquement après `DELIVERED` ; note 1 à 5 + commentaire.
- CA2 : L'avis est `PENDING` puis modéré ; le transporteur peut répondre une fois.

**US-CLI-19 — Consulter mon historique**
- CA1 : Recherche par référence, numéro de suivi, date, statut, transporteur ; export CSV ; bouton « Réexpédier » qui préremplit une nouvelle recherche.

**US-CLI-20 — Utiliser l'assistant IA**
- CA1 : L'assistant peut rechercher des offres, expliquer un tarif, donner le statut d'un envoi **de mon compte**, répondre à la FAQ, ouvrir un ticket.
- CA2 : Toute action engageante (annulation, paiement) demande ma confirmation explicite dans l'interface.

## 5. Règles de gestion spécifiques

| ID | Règle |
|---|---|
| RG-CLI-01 | Un client peut avoir des réservations chez plusieurs transporteurs ; une réservation concerne un seul transporteur. |
| RG-CLI-02 | Poids déclaré vs pesé : si l'écart à la pesée agent dépasse 10 % `[À CLARIFIER]`, un complément est demandé avant le départ ; sans paiement sous 48 h, retour à l'expéditeur ou annulation. |
| RG-CLI-03 | Marchandises interdites (liste par transporteur et par pays) : la saisie d'une description correspondante bloque la réservation. |
| RG-CLI-04 | La valeur déclarée détermine le plafond d'indemnisation, sauf assurance optionnelle souscrite. |
| RG-CLI-05 | Le client ne voit jamais le montant de la commission LogiFlow. |
| RG-CLI-06 | Le numéro de téléphone du chauffeur est masqué (appel via numéro relais si disponible). |

## 6. Événements produits

`BookingCreated`, `PaymentAuthorized`, `BookingCancelled`, `ReturnRequested`, `ClaimOpened`, `ReviewSubmitted`.

## 7. Cas limites

- Double clic sur « Payer » : une seule tentative active par réservation (idempotence côté backend).
- Webhook PSP en retard après annulation : le paiement est remboursé automatiquement.
- Transporteur suspendu après réservation confirmée : l'expédition continue, le client est informé si un retard est prévu.

## 8. Questions ouvertes

- `[À CLARIFIER]` Durée de validité des devis.
- `[À CLARIFIER]` Vendeur contractuel et émetteur de la facture.
- `[À CLARIFIER]` Délais de réclamation dommages/perte.
