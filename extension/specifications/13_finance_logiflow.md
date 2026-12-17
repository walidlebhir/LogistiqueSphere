# 13 — Finance LogiFlow

**Application :** Odoo (Invoicing, Accounting, `logiflow_commission_manager`, `logiflow_settlement_manager`, `logiflow_analytics`)
**Rôle interne :** Finance (MFA, double validation des actions sensibles)
**Interfaces :** événements Spring Boot → Odoo (transactions, commissions), webhooks PSP → Spring Boot, `GET /internal/analytics`

---

## 1. Rôle

Gère l'argent de la plateforme : règles de commission, comptabilisation des transactions, facturation des abonnements et commissions, rapprochement des encaissements et des versements PSP, règlement des transporteurs, litiges et remboursements, indicateurs (MRR, GMV, commissions).

## 2. Comment l'application gère la commission et le règlement

1. **Règle de commission** définie dans Odoo par service, transporteur, pays, canal, avec dates d'effet et exceptions.
2. À la confirmation d'une réservation, Spring Boot applique la règle en vigueur (synchronisée) et **fige** `commission_snapshot` : `odoo_rule_ref`, taux, base, montant, brut transporteur.
3. L'événement `CommissionCalculated` part par l'outbox vers Odoo (`odoo_sync_status = SENT → ACKNOWLEDGED`).
4. Après livraison et délai de réclamation, la réservation devient une `settlement_line` du règlement de la période.
5. La finance valide le lot (double validation) → `PROCESSING` → ordre de versement au PSP → webhook `payout.paid` → `PAID`.
6. Odoo rapproche le relevé bancaire/PSP avec les écritures → `RECONCILED` (`SettlementReconciled`).

## 3. User stories

**US-FIN-01 — Définir les règles de commission**
- CA1 : Règle : périmètre (service, transporteur, pays, canal), taux % et/ou montant fixe, minimum, dates d'effet.
- CA2 : Priorité : exception transporteur > règle service/pays > règle par défaut.
- CA3 : Une modification ne s'applique qu'aux réservations confirmées après sa date d'effet.

**US-FIN-02 — Comptabiliser les transactions**
- CA1 : Chaque paiement capturé, remboursement et commission reçus de Spring Boot génère les écritures (compte client/PSP, produit commission, dette transporteur).
- CA2 : Déduplication par identifiant d'événement : un événement rejoué ne crée pas de double écriture.

**US-FIN-03 — Facturer**
- CA1 : Factures d'abonnement (récurrentes) et factures de commission (périodiques) aux transporteurs ; avoirs en cas de remboursement.
- CA2 : Les factures sont consultables par le transporteur dans l'app Business (lecture via API).

**US-FIN-04 — Gérer les règlements transporteurs**
- CA1 : Liste des règlements par période et transporteur : brut, commissions, remboursements, net.
- CA2 : Mettre `ON_HOLD` (litige, RIB en revalidation, fraude suspectée) avec motif ; lever la retenue.
- CA3 : Valider un lot de versements : **deux validateurs différents** au-delà d'un seuil `[À CLARIFIER]`.
- CA4 : Échec de versement (`FAILED`) : motif PSP, correction, nouvelle tentative.

**US-FIN-05 — Traiter remboursements et litiges**
- CA1 : Remboursement total/partiel approuvé (suite à réclamation) → appel PSP via Spring Boot → `RefundCompleted` → commission recalculée (`recalculateAfterRefund`), ligne de règlement ajustée.
- CA2 : Litige carte (chargeback) reçu par webhook → paiement `DISPUTED`, ligne de règlement `ON_HOLD` jusqu'à issue.

**US-FIN-06 — Rapprocher**
- CA1 : Rapprochement automatique PSP ↔ Odoo ↔ Spring Boot (montants, références) ; écarts listés avec cause probable.
- CA2 : Rapprochement périodique complet (même si aucun écart signalé).

**US-FIN-07 — Indicateurs**
- CA1 : MRR, churn, GMV, commissions, take rate, transporteurs actifs, volumes, remboursements, délai moyen de versement.

## 4. Règles de gestion

| ID | Règle |
|---|---|
| RG-FIN-01 | Exemple de référence : 200 MAD, commission 10 % → 20 MAD LogiFlow, 180 MAD brut transporteur, avant taxes et frais. |
| RG-FIN-02 | Remboursement partiel de 50 MAD → base 150, commission 15, brut 135 (la commission est proportionnelle sauf règle contraire). |
| RG-FIN-03 | Le PSP détient et déplace les fonds ; Odoo comptabilise et rapproche. Aucune écriture directe de Spring Boot dans Odoo. |
| RG-FIN-04 | Webhooks PSP signés et dédupliqués par `psp_reference`. |
| RG-FIN-05 | Toute action financière manuelle est journalisée avec justification. |

## 5. Questions ouvertes

- `[À CLARIFIER]` PSP marketplace retenu (fonds séquestrés, split payment) et disponibilité au Maroc.
- `[À CLARIFIER]` Vendeur contractuel, émetteur des factures clients, TVA sur commission.
- `[À CLARIFIER]` Seuil de double validation.
