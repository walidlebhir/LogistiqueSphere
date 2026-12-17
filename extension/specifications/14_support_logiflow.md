# 14 — Support LogiFlow et auditeur

**Application :** Odoo Helpdesk + `logiflow_support_connector` ; vue support restreinte via Spring Boot
**Rôles internes :** Agent support, Superviseur support, Auditeur
**Modules backend :** `support`, `tracking` (lecture), `booking` (lecture), `audit`

---

## 1. Rôles

| Rôle | Responsabilités | Limites |
|---|---|---|
| Agent support | Traiter les tickets clients et transporteurs, diagnostiquer, coordonner avec le transporteur | Accès **minimal** : uniquement les objets liés au ticket, en lecture, pas d'accès global aux comptes |
| Superviseur support | Affectation, escalade, SLA, satisfaction, gestes commerciaux (avec finance) | Idem + rapports |
| Auditeur | Lecture des journaux d'audit et rapports | Aucune modification |

## 2. Comment l'application gère une réclamation

```mermaid
sequenceDiagram
    actor Cl as Client
    participant BE as Spring Boot
    participant OD as Odoo Helpdesk
    actor Sp as Support
    actor Tr as Transporteur
    Cl->>BE: Ouvre réclamation (colis endommagé + photos)
    BE->>BE: support_ticket_reference (OPEN)
    BE->>OD: Crée ticket (réf. réservation/expédition/colis/tenant)
    OD-->>BE: odoo_ticket_id
    Sp->>OD: Prend en charge (IN_PROGRESS)
    Sp->>BE: Consulte historique de l'expédition (accès lié au ticket)
    Sp->>Tr: Demande d'explication / incident
    Tr-->>Sp: Réponse + preuves
    Sp->>Cl: Demande complément (WAITING_CUSTOMER)
    Sp->>OD: Décision : indemnisation → finance
    OD->>BE: Statut RESOLVED (synchronisé)
    BE->>Cl: Notification + enquête de satisfaction
```

## 3. User stories

**US-SUP-01 — Recevoir les tickets**
- CA1 : Tickets créés depuis Marketplace, Business, app Driver (via transporteur), assistant IA ou email ; tous rattachés à un utilisateur et, si possible, à une réservation/expédition/colis/tenant.
- CA2 : Catégories : `LOST`, `DAMAGED`, `DELAY`, `PAYMENT`, `SUBSCRIPTION`, `OTHER` ; priorité calculée (valeur déclarée, ancienneté, client B2B).

**US-SUP-02 — Voir le contexte nécessaire**
- CA1 : Depuis le ticket, accès en lecture à : timeline de l'expédition, POD, incidents, paiement et remboursements de la réservation concernée.
- CA2 : Chaque consultation est journalisée (`audit_event`, action `SUPPORT_ACCESS`) avec le ticket justificatif.
- CA3 : Aucun accès aux autres réservations du client ni aux données privées du tenant hors ticket.

**US-SUP-03 — Échanger avec le client et le transporteur**
- CA1 : Messages synchronisés dans les deux sens (Odoo ↔ app client/Business) ; pièces jointes.
- CA2 : Statut `WAITING_CUSTOMER` suspend le SLA ; relance automatique après 3 jours, clôture après 7 jours sans réponse `[À CLARIFIER]`.

**US-SUP-04 — Escalader**
- CA1 : Escalade vers superviseur, finance (remboursement), conformité (fraude transporteur) ; statut `ESCALATED`.

**US-SUP-05 — Résoudre**
- CA1 : Résolution avec catégorie de cause (transporteur, client, plateforme, force majeure) et action (remboursement, réexpédition, geste commercial, aucune).
- CA2 : `RESOLVED` puis `CLOSED` après confirmation ou délai ; enquête de satisfaction.

**US-SUP-06 — Respecter les SLA**
- CA1 : SLA de première réponse et de résolution par catégorie et priorité ; alertes avant dépassement ; tableau de bord.

**US-SUP-07 — Auditer (auditeur)**
- CA1 : Recherche dans les journaux : acteur, action, entité, tenant, période, `correlation_id` ; export.
- CA2 : Rapports : accès support, actions financières, changements de rôles, suspensions.

## 4. Règles de gestion

| ID | Règle |
|---|---|
| RG-SUP-01 | Le ticket vit dans Odoo ; Spring Boot ne garde que `support_ticket_reference` (id Odoo, liens, catégorie, statut, `last_synced_at`). |
| RG-SUP-02 | Si Odoo est indisponible, le ticket est créé localement et synchronisé plus tard (outbox) ; le client reçoit un numéro provisoire. |
| RG-SUP-03 | Le support ne peut pas modifier un statut d'expédition ; il demande au transporteur. |
| RG-SUP-04 | Une indemnisation passe toujours par la finance (pas de remboursement direct par le support). |
| RG-SUP-05 | L'assistant IA peut créer un ticket mais transfère vers un humain sur demande ou après échec. |

## 5. Événements

`SupportTicketCreated`, `TicketStatusChanged`, `TicketEscalated`, `TicketResolved`.
