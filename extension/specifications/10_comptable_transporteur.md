# 10 — Comptable du transporteur

**Application :** Business (React)
**Rôle technique :** `employee.role = ACCOUNTANT` (MFA obligatoire)
**Modules backend :** `payment`, `commission`, `settlement`, `subscription` (lecture), `reporting`
**Fonctions couvertes :** BUS-22, BUS-23, BUS-24 (lecture), BUS-25 (finance)

---

## 1. Rôle

Suit l'argent **côté transporteur** : recettes des réservations, commissions prélevées par LogiFlow, remboursements, reversements (règlements), espèces COD, et produit les exports pour sa comptabilité interne. Il ne modifie aucun montant calculé par la plateforme : il consulte, rapproche, conteste.

## 2. Comment l'application gère la fonction « finance d'une réservation »

```mermaid
flowchart LR
    P[Paiement client<br/>CAPTURED 200] --> C[Commission<br/>20 LogiFlow / 180 transporteur]
    C --> D{Expédition DELIVERED ?}
    D -->|oui| E[settlement_line 180<br/>règlement ELIGIBLE]
    D -->|litige| H[ON_HOLD]
    E --> PR[PROCESSING : virement PSP]
    PR --> PA[PAID]
    PA --> R[RECONCILED<br/>rapprochement Odoo]
    RF[Remboursement 50] -.->|recalcul| C
```

## 3. User stories

**US-CPT-01 — Voir les transactions**
- CA1 : Par réservation : montant client, devise, statut paiement, commission (taux, montant, règle), montant brut transporteur, remboursements, montant ajusté, ligne de règlement associée.
- CA2 : Filtres : période, statut, canal (marketplace / direct / API), offre.

**US-CPT-02 — Consulter les règlements**
- CA1 : Liste des `settlement` par période : brut, commissions, remboursements, net, statut, référence de virement PSP, date de paiement.
- CA2 : Détail des lignes ; téléchargement du relevé PDF et CSV.
- CA3 : Notification quand un règlement passe `PAID`.

**US-CPT-03 — Contester une ligne**
- CA1 : J'ouvre un ticket support catégorie `PAYMENT` lié à la ligne ; la ligne peut passer `ON_HOLD` par la finance LogiFlow.

**US-CPT-04 — Suivre et rapprocher le COD**
- CA1 : Par chauffeur et par jour : COD attendu (POD), remis à l'agence, écart.
- CA2 : Par client B2B : COD collecté, à reverser, reversé (date, référence).
- CA3 : Un écart non résolu sous 48 h crée une alerte à l'admin.

**US-CPT-05 — Rembourser**
- CA1 : Les remboursements sont initiés par la plateforme (annulation, refus, réclamation acceptée) ; je vois leur impact : commission recalculée (`adjusted_amount`), ligne de règlement ajustée ou déduite du prochain règlement si déjà payé.

**US-CPT-06 — Export comptable**
- CA1 : Export CSV/Excel des ventes, commissions, remboursements, règlements, COD, par période, avec colonnes compatibles avec un import comptable (date, pièce, compte, libellé, débit, crédit, devise).

**US-CPT-07 — Consulter l'abonnement et les factures LogiFlow**
- CA1 : Factures d'abonnement et de commission émises par LogiFlow (Odoo), statut de paiement, téléchargement PDF.

**US-CPT-08 — Indicateurs financiers**
- CA1 : CA brut, commissions, net, panier moyen, taux de remboursement, délai moyen de règlement.

## 4. Règles de gestion

| ID | Règle |
|---|---|
| RG-CPT-01 | Une réservation devient éligible au règlement quand son expédition est `DELIVERED` et que le délai de réclamation est écoulé `[À CLARIFIER : J+X]`. |
| RG-CPT-02 | Une réservation ne figure qu'une fois dans un règlement (`UQ settlement_id, booking_id`) et dans un seul règlement non annulé. |
| RG-CPT-03 | Net du règlement = Σ brut transporteur − Σ remboursements à sa charge − frais éventuels. |
| RG-CPT-04 | Un remboursement après paiement du règlement est déduit du règlement suivant (solde négatif reporté). |
| RG-CPT-05 | Changement de RIB → règlements `ON_HOLD` jusqu'à revalidation conformité (RG-ADM-04). |
| RG-CPT-06 | Toutes les valeurs sont affichées dans la devise de la transaction ; pas de conversion implicite. |

## 5. Événements reçus

`PaymentCaptured`, `RefundCompleted`, `CommissionCalculated`, `SettlementEligible`, `SettlementPaid`, `SettlementReconciled`.

## 6. Questions ouvertes

- `[À CLARIFIER]` Fréquence des règlements (hebdomadaire, bimensuelle, mensuelle).
- `[À CLARIFIER]` Remboursement à la charge du transporteur ou de LogiFlow selon la cause.
