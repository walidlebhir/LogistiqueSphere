# 11 — Transporteur partenaire (sous-traitant) et fonction douane

**Application :** Business (React) pour un partenaire tenant LogiFlow ; API pour un partenaire externe
**Rôle technique :** tenant opérateur d'un segment (`transport_leg.operator_tenant_id`) ; employés `AGENT`/`DISPATCHER` pour la douane
**Modules backend :** `transport-leg`, `tracking`, `customs`, `integration`
**Fonctions couvertes :** BUS-17, BUS-18, §7 des spécifications fonctionnelles (national/international, douane)

---

## Partie A — Transporteur partenaire / sous-traitant

### A.1 Rôle

Transporteur qui exécute **une partie** d'une expédition pour le compte du transporteur contractant : segment aérien/maritime, livraison du dernier kilomètre à l'étranger, ou desserte d'une zone éloignée en national. Il peut être :
- **un tenant LogiFlow** (il utilise l'app Business et ses propres chauffeurs) ;
- **un partenaire externe** (échange par API/webhooks ou saisie manuelle par le transporteur contractant).

### A.2 Comment l'application gère un segment partenaire

```mermaid
sequenceDiagram
    participant TC as Transporteur contractant
    participant BE as Backend
    participant PA as Partenaire
    TC->>BE: Crée segment n (operator = partenaire)
    BE->>PA: Notification / webhook segment PLANNED
    PA->>BE: Accepte, planifie (ASSIGNED)
    TC->>PA: Remise physique des colis
    PA->>BE: Scan réception = HANDOVER (preuve)
    BE->>BE: Segment n-1 HANDED_OVER→COMPLETED, segment n STARTED
    PA->>BE: Événements de transit / livraison
    BE->>TC: Statuts synchronisés
```

### A.3 User stories

**US-PRT-01 — Gérer mes partenaires (côté transporteur contractant)**
- CA1 : Liste des partenaires autorisés : identité, pays, modes, contrat (dates, tarifs de sous-traitance), mode d'échange (tenant / API / manuel).
- CA2 : Un partenaire ne peut recevoir un segment que si le contrat est actif.

**US-PRT-02 — Attribuer un segment**
- CA1 : Le dispatcher choisit le partenaire pour un segment ; départ, arrivée, mode, horaires prévus.
- CA2 : Le partenaire est notifié ; il accepte ou refuse (motif).

**US-PRT-03 — Voir uniquement mon segment (côté partenaire)**
- CA1 : Je vois : colis (codes-barres, poids, dimensions), adresses de départ/arrivée du segment, contact nécessaire, documents douaniers si mon segment franchit une frontière, statut.
- CA2 : Je ne vois **jamais** : prix client, commission, identité de paiement, autres segments, historique du client.

**US-PRT-04 — Prouver la remise (handover)**
- CA1 : Chaque transfert de garde est scanné par la partie qui reçoit, avec signature/photo/document (LTA, connaissement).
- CA2 : `tracking_event HANDOVER`, `handover_proof_url` renseigné ; le segment précédent passe `HANDED_OVER` puis `COMPLETED`.

**US-PRT-05 — Remonter mes statuts par API**
- CA1 : `POST /api/v1/legs/{id}/events` signé, idempotent (`idempotency_key`), `source = PARTNER_API`.
- CA2 : Mapping des statuts du partenaire vers les types d'événements LogiFlow, configuré par partenaire.

### A.4 Règles

| ID | Règle |
|---|---|
| RG-PRT-01 | Chaque segment a exactement un opérateur, un mode, un départ, une arrivée, un statut et une preuve de transfert. |
| RG-PRT-02 | Les segments sont ordonnés (`sequence` unique par expédition) ; le segment n ne peut démarrer qu'après remise du segment n-1. |
| RG-PRT-03 | Le client voit un suivi de bout en bout unique, quel que soit l'opérateur. |
| RG-PRT-04 | Un partenaire externe sans API : le transporteur contractant saisit les événements (source `SYSTEM`, acteur = son employé). |

---

## Partie B — Fonction douane (international)

### B.1 Qui fait quoi

| Acteur | Action |
|---|---|
| Client (expéditeur) | Déclare contenu, quantité, valeur, devise, pays d'origine, code HS, payeur des droits ; fournit la facture commerciale |
| Assistant IA douane | Aide à choisir le code HS et à compléter les documents (sans garantir la conformité) |
| Agent hub export | Vérifie la complétude des documents avant départ |
| Partenaire / transitaire | Soumet la déclaration, met à jour le statut douanier |
| Destinataire | Paie les droits si `duties_payer = RECIPIENT` |
| Dispatcher | Décide en cas de rejet (retour, destruction, correction) |

### B.2 Cycle douanier

```mermaid
stateDiagram-v2
    [*] --> DRAFT : déclaration client
    DRAFT --> SUBMITTED : documents complets, soumis
    SUBMITTED --> CLEARED : mainlevée
    SUBMITTED --> HELD : contrôle / document manquant / droits impayés
    HELD --> SUBMITTED : complément fourni
    HELD --> REJECTED : refus
    CLEARED --> [*]
    REJECTED --> [*]
```

Effet sur l'expédition : `HELD` → `CUSTOMS_HOLD` ; `CLEARED` → retour `IN_TRANSIT` ; `REJECTED` → `RETURNING` (ou `LOST`/destruction selon décision).

### B.3 User stories

**US-PRT-06 — Déclarer le contenu (client)**
- CA1 : Une ligne par type d'article : description, code HS (6 à 10 chiffres), quantité, valeur unitaire, devise, pays d'origine.
- CA2 : La somme des valeurs déclarées = valeur totale de l'expédition.
- CA3 : Marchandise réglementée ou interdite dans le pays de destination → blocage avec explication.

**US-PRT-07 — Générer les documents**
- CA1 : Facture commerciale / pro forma, liste de colisage, CN22 (≤ seuil de valeur) ou CN23 **uniquement si régime postal**, certificat d'origine si demandé.
- CA2 : Documents en PDF, stockés en privé, liens temporaires.

**US-PRT-08 — Suivre la retenue douanière**
- CA1 : Le client et le destinataire voient « Retenu en douane » avec l'action attendue (document à fournir, droits à payer avec montant).
- CA2 : Paiement des droits par lien PSP ; à confirmation, statut mis à jour.

### B.4 Règles

| ID | Règle |
|---|---|
| RG-DOU-01 | Le devis international distingue prix garanti et droits/taxes **estimés** ; la plateforme ne garantit pas le dédouanement. |
| RG-DOU-02 | Pas de départ d'un segment transfrontalier sans documents au statut au moins `DRAFT` complet. |
| RG-DOU-03 | Taux de change et date conservés sur le devis ; les droits réels peuvent différer de l'estimation. |
| RG-DOU-04 | Responsable du paiement des droits (`SENDER` = DDP, `RECIPIENT` = DAP) fixé à la réservation. |

### B.5 Questions ouvertes

- `[À CLARIFIER]` Intégration avec un système douanier (ex. BADR au Maroc) ou saisie manuelle par transitaire.
- `[À CLARIFIER]` Partenaires internationaux et pays pilotes.
