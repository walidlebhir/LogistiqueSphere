# -*- coding: utf-8 -*-
"""Mouvements financiers reçus de Spring Boot (spécification 15 §2).

Paiements capturés, remboursements, commissions LogiFlow et reversements rapprochés. Le PSP et Spring Boot
restent la source de vérité de l'argent ; Odoo en garde le journal pour le suivi commercial et la
facturation des commissions. Unicité (type, identifiant Spring) : un événement renvoyé ne crée pas de doublon.
"""
from odoo import api, fields, models

from .logiflow_inbox_event import LogiflowPayloadError, _amount, _required

TRANSACTION_TYPES = [
    ("payment", "Paiement capturé"),
    ("refund", "Remboursement"),
    ("commission", "Commission LogiFlow"),
    ("settlement", "Reversement transporteur"),
]

# Type d'événement → (type de mouvement, champ identifiant, champ montant)
EVENT_MAPPING = {
    "PaymentCaptured": ("payment", "paymentId", "amount"),
    "RefundCompleted": ("refund", "refundId", "amount"),
    "CommissionCalculated": ("commission", "commissionId", "commissionAmount"),
    "SettlementReconciled": ("settlement", "settlementId", "netAmount"),
}


class LogiflowFinanceTransaction(models.Model):
    _name = "logiflow.finance.transaction"
    _description = "Mouvement financier LogiFlow"
    _order = "occurred_date desc, id desc"

    name = fields.Char("Libellé", compute="_compute_name", store=True)
    transaction_type = fields.Selection(TRANSACTION_TYPES, "Type", required=True, readonly=True, index=True)
    external_id = fields.Char("Identifiant Spring Boot", required=True, readonly=True, index=True)
    dossier_id = fields.Many2one("logiflow.carrier.dossier", "Transporteur", readonly=True, index=True,
                                 ondelete="set null")
    tenant_id = fields.Char("Tenant", readonly=True, index=True)
    booking_ref = fields.Char("Réservation", readonly=True, index=True)
    payment_ref = fields.Char("Paiement", readonly=True, index=True)
    currency_id = fields.Many2one("res.currency", "Devise", required=True, readonly=True)
    amount = fields.Monetary("Montant", currency_field="currency_id", readonly=True)
    occurred_date = fields.Datetime("Date", readonly=True)

    _external_unique = models.Constraint("UNIQUE(transaction_type, external_id)",
                                         "Ce mouvement a déjà été reçu de Spring Boot.")

    @api.depends("transaction_type", "external_id")
    def _compute_name(self):
        labels = dict(TRANSACTION_TYPES)
        for tx in self:
            tx.name = "%s %s" % (labels.get(tx.transaction_type, ""), (tx.external_id or "")[:8])

    @api.model
    def _receive(self, event_type, payload):
        """Enregistre le mouvement d'un événement financier. Idempotent par (type, identifiant)."""
        if event_type not in EVENT_MAPPING:
            raise LogiflowPayloadError("Événement financier inconnu : %s" % event_type)
        tx_type, id_field, amount_field = EVENT_MAPPING[event_type]
        external_id = _required(payload, id_field, 64)
        existing = self.search([("transaction_type", "=", tx_type), ("external_id", "=", external_id)], limit=1)
        if existing:
            return existing
        currency_code = _required(payload, "currency", 3).upper()
        currency = self.env["res.currency"].with_context(active_test=False).search(
            [("name", "=", currency_code)], limit=1)
        if not currency:
            raise LogiflowPayloadError("Devise inconnue dans Odoo : %s" % currency_code)
        tenant_id = payload.get("tenantId")
        dossier = self.env["logiflow.carrier.dossier"]
        if tenant_id:
            dossier = dossier.with_context(active_test=False).search([("tenant_id", "=", tenant_id)], limit=1)
        return self.create({
            "transaction_type": tx_type,
            "external_id": external_id,
            "tenant_id": tenant_id or False,
            "dossier_id": dossier.id or False,
            "booking_ref": payload.get("bookingId") or False,
            "payment_ref": payload.get("paymentId") or False,
            "currency_id": currency.id,
            "amount": _amount(payload, amount_field),
            "occurred_date": self.env["logiflow.carrier.dossier"]._parse_instant(payload.get("occurredAt")),
        })
