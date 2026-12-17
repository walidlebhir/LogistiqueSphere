# 03 — Client professionnel (B2B, e-commerçant)

**Application :** Marketplace (React) + API publique
**Rôle technique :** `customer.type = BUSINESS`, rattaché à `customer_organization`, `org_role = OWNER | MEMBER`
**Modules backend :** `customer`, `booking`, `shipment`, `payment`, `integration` (API, webhooks), `tracking`, `support`
**Fonctions couvertes :** CLI-02, CLI-19, CLI-21 + tout ce que fait le client particulier (fichier 02)

---

## 1. Rôle

Entreprise qui expédie régulièrement (e-commerce, PME, industriel). Elle partage un compte d'organisation entre plusieurs collaborateurs, crée des expéditions en masse, s'intègre par API et reçoit des factures à son nom.

## 2. Sous-rôles

| Rôle | Droits |
|---|---|
| OWNER | Tout : collaborateurs, facturation, clés API, webhooks, toutes les réservations de l'organisation |
| MEMBER | Créer et suivre des réservations, voir celles de l'organisation `[À CLARIFIER : seulement les siennes ?]`, pas de gestion de clés ni de collaborateurs |

## 3. User stories

### 3.1 Organisation

**US-B2B-01 — Créer mon organisation**
- CA1 : Raison sociale, ICE / numéro de TVA, email de facturation, adresse de facturation.
- CA2 : Le créateur devient `OWNER`. Les factures portent la raison sociale et l'identifiant fiscal.

**US-B2B-02 — Inviter des collaborateurs**
- CA1 : L'OWNER invite par email ; l'invité crée ou relie son compte global et devient `MEMBER`.
- CA2 : L'OWNER peut retirer un membre ; ses réservations restent dans l'organisation.
- CA3 : Une organisation doit toujours avoir au moins un OWNER.

**US-B2B-03 — Carnet de destinataires**
- CA1 : Import CSV / saisie de destinataires réutilisables (adresses `customer_id` de l'organisation).
- CA2 : Déduplication sur (nom, téléphone, adresse normalisée).

### 3.2 Expéditions en masse

**US-B2B-04 — Importer un fichier CSV d'expéditions**
- CA1 : Modèle CSV fourni (destinataire, adresse, téléphone, poids, dimensions, contenu, valeur, COD, référence commande).
- CA2 : Validation ligne par ligne avant création ; rapport d'erreurs téléchargeable (ligne, colonne, motif).
- CA3 : Je choisis le transporteur/offre pour tout le lot ou laisse le moteur choisir l'offre la moins chère compatible par ligne.
- CA4 : Le lot crée une réservation par transporteur avec N expéditions ; les quotas du transporteur (`SHIPMENTS`) sont vérifiés.
- CA5 : Import idempotent : réimporter le même fichier (même `référence commande`) ne crée pas de doublons.

**US-B2B-05 — Imprimer les étiquettes en lot**
- CA1 : PDF multi-étiquettes (A4 ou format thermique 10×15) + manifeste de remise listant tous les colis pour signature du chauffeur.

**US-B2B-06 — Paiement sur compte / fin de mois**
- CA1 : Si un contrat B2B l'autorise, les réservations passent `PENDING_ACCEPTANCE` sans paiement immédiat et sont facturées périodiquement `[À CLARIFIER : géré par Odoo ou par le PSP]`.

### 3.3 Intégration API

**US-B2B-07 — Gérer les clés API**
- CA1 : L'OWNER crée des clés avec droits limités (`quotes:read`, `bookings:write`, `tracking:read`), expiration, et peut les révoquer.
- CA2 : La clé n'est affichée qu'une fois ; seul son hash est stocké.
- CA3 : Limite de débit par clé ; les appels sont comptés.

**US-B2B-08 — Créer des expéditions par API**
- CA1 : `POST /api/v1/quotes` puis `POST /api/v1/bookings` avec en-tête `Idempotency-Key`.
- CA2 : Réponse : référence, numéros de suivi, URL des étiquettes (liens temporaires).

**US-B2B-09 — Recevoir des webhooks**
- CA1 : J'enregistre une URL HTTPS et je choisis les événements (`booking.confirmed`, `shipment.status_changed`, `shipment.delivered`, `shipment.failed`).
- CA2 : Chaque webhook est signé (HMAC-SHA256 + horodatage) ; retries avec backoff sur 24 h ; journal des livraisons consultable et rejouable.

**US-B2B-10 — Connecteurs e-commerce**
- CA1 : Connecteur (ex. WooCommerce, Shopify, YouCan) `[À CLARIFIER : lesquels]` : les commandes payées deviennent des expéditions en brouillon ; le numéro de suivi est renvoyé à la boutique.

### 3.4 Pilotage

**US-B2B-11 — Tableau de bord**
- CA1 : Volume par période, taux de livraison, délais moyens, échecs, montants COD à recevoir, dépenses par transporteur.
- CA2 : Export CSV/Excel.

**US-B2B-12 — Suivi des montants COD**
- CA1 : Pour chaque expédition COD : montant, statut (à collecter, collecté, reversé), date de reversement.

## 4. Règles de gestion

| ID | Règle |
|---|---|
| RG-B2B-01 | Toutes les réservations d'un membre appartiennent à l'organisation ; la facture est au nom de l'organisation. |
| RG-B2B-02 | Les tarifs négociés d'un transporteur pour cette organisation (contrat client propre) priment sur les tarifs publics s'ils sont plus favorables et valides. |
| RG-B2B-03 | COD : montant ≤ plafond de l'offre ; le reversement au client B2B suit le contrat du transporteur (délai J+X). |
| RG-B2B-04 | Une clé API ne peut agir que pour son organisation ; une clé révoquée est refusée immédiatement. |
| RG-B2B-05 | Les appels API sont journalisés (`audit_event`) avec la clé (identifiant, jamais la valeur). |

## 5. Entités

`customer_organization`, `customer`, `address`, `booking` (`channel = API` ou `MARKETPLACE`), `shipment`, `parcel`, `payment`, `support_ticket_reference`.
À ajouter au modèle : `api_key`, `webhook_subscription`, `webhook_delivery`, `import_batch` `[À CLARIFIER]`.

## 6. Questions ouvertes

- `[À CLARIFIER]` Paiement différé pour clients B2B : qui porte le risque ?
- `[À CLARIFIER]` Visibilité des réservations entre membres.
- `[À CLARIFIER]` Liste des connecteurs e-commerce prioritaires au Maroc.
