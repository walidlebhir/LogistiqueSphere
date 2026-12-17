# -*- coding: utf-8 -*-
"""Tickets de support LogiFlow (spécification 15 §3).

Odoo est propriétaire du ticket et de son statut. Un ticket ouvert dans l'application LogiFlow arrive par
l'événement SupportTicketRequested ; son numéro Odoo (« LF-TCK-00001 ») est renvoyé à Spring Boot dans
l'accusé de réception. Chaque changement de statut est renvoyé à Spring Boot par la file d'intégration
(``PUT /internal/support-tickets/{numéro}/status``), avec la date du changement pour ignorer les envois
arrivés dans le désordre.
"""
from odoo import api, fields, models

from .logiflow_inbox_event import TICKET_CATEGORIES, LogiflowPayloadError, _required

TICKET_STATES = [
    ("open", "Ouvert"),
    ("in_progress", "En cours"),
    ("waiting_customer", "Attente client"),
    ("escalated", "Escaladé"),
    ("resolved", "Résolu"),
    ("closed", "Clôturé"),
]
CATEGORY_LABELS = [
    ("LOST", "Colis perdu"),
    ("DAMAGED", "Colis endommagé"),
    ("DELAY", "Retard"),
    ("PAYMENT", "Paiement"),
    ("SUBSCRIPTION", "Abonnement"),
    ("OTHER", "Autre"),
]


class LogiflowSupportTicket(models.Model):
    _name = "logiflow.support.ticket"
    _description = "Ticket de support LogiFlow"
    _inherit = ["mail.thread", "mail.activity.mixin"]
    _order = "id desc"

    name = fields.Char("Numéro", required=True, readonly=True, copy=False, default="/", index=True)
    spring_ticket_id = fields.Char("Identifiant LogiFlow", required=True, readonly=True, index=True, copy=False)
    subject = fields.Char("Objet", required=True, readonly=True)
    description = fields.Text("Description", readonly=True)
    category = fields.Selection(CATEGORY_LABELS, "Catégorie", required=True, readonly=True)
    dossier_id = fields.Many2one("logiflow.carrier.dossier", "Transporteur", readonly=True, index=True,
                                 ondelete="set null")
    tenant_id = fields.Char("Tenant", readonly=True, index=True)
    opened_by_ref = fields.Char("Utilisateur LogiFlow", readonly=True)
    booking_ref = fields.Char("Réservation", readonly=True)
    shipment_ref = fields.Char("Expédition", readonly=True)
    parcel_ref = fields.Char("Colis", readonly=True)
    user_id = fields.Many2one("res.users", "Agent", tracking=True)
    state = fields.Selection(TICKET_STATES, "Statut", default="open", required=True, tracking=True, index=True)
    state_date = fields.Datetime("Statut changé le", readonly=True, default=fields.Datetime.now)
    requested_date = fields.Datetime("Demandé le", readonly=True)
    integration_job_ids = fields.One2many("logiflow.integration.job", "ticket_id", "Synchronisation")

    _spring_unique = models.Constraint("UNIQUE(spring_ticket_id)", "Ce ticket LogiFlow existe déjà.")

    @api.model
    def _receive(self, payload):
        """Crée le ticket demandé depuis LogiFlow. Idempotent par identifiant LogiFlow."""
        spring_id = _required(payload, "ticketReferenceId", 64)
        existing = self.search([("spring_ticket_id", "=", spring_id)], limit=1)
        if existing:
            return existing
        category = _required(payload, "category", 20).upper()
        if category not in TICKET_CATEGORIES:
            raise LogiflowPayloadError("Catégorie de ticket inconnue : %s" % category)
        tenant_id = payload.get("tenantId")
        dossier = self.env["logiflow.carrier.dossier"]
        if tenant_id:
            dossier = dossier.with_context(active_test=False).search([("tenant_id", "=", tenant_id)], limit=1)
        ticket = self.create({
            "name": self.env["ir.sequence"].next_by_code("logiflow.support.ticket") or "/",
            "spring_ticket_id": spring_id,
            "subject": _required(payload, "subject", 200),
            "description": _required(payload, "description", 4000),
            "category": category,
            "tenant_id": tenant_id or False,
            "dossier_id": dossier.id or False,
            "opened_by_ref": payload.get("openedByUserId") or False,
            "booking_ref": payload.get("bookingId") or False,
            "shipment_ref": payload.get("shipmentId") or False,
            "parcel_ref": payload.get("parcelId") or False,
            "requested_date": self.env["logiflow.carrier.dossier"]._parse_instant(payload.get("occurredAt")),
        })
        ticket.message_post(body=self.env._("Ticket ouvert depuis l'application LogiFlow."))
        return ticket

    def write(self, vals):
        if "state" not in vals:
            return super().write(vals)
        changed = self.filtered(lambda t: t.state != vals["state"])
        vals = dict(vals, state_date=fields.Datetime.now())
        result = super().write(vals)
        # Renvoie le nouveau statut à Spring Boot (file d'intégration : relances, ordre par ticket).
        for ticket in changed:
            ticket._enqueue_status_sync()
        return result

    def _enqueue_status_sync(self):
        self.ensure_one()
        job = self.env["logiflow.integration.job"].sudo().create({
            "ticket_id": self.id,
            "job_type": "ticket_status",
            "payload": {"status": self.state.upper(),
                        "updatedAt": fields.Datetime.to_string(self.state_date).replace(" ", "T") + "Z"},
        })
        if not self.env.context.get("logiflow_defer_sync"):
            self.integration_job_ids.sudo()._process_in_order()
        return job

    # ------------------------------------------------------------------ boutons

    def action_take(self):
        self.write({"state": "in_progress", "user_id": self.env.user.id})

    def action_wait_customer(self):
        self.write({"state": "waiting_customer"})

    def action_escalate(self):
        self.write({"state": "escalated"})

    def action_resolve(self):
        self.write({"state": "resolved"})

    def action_close(self):
        self.write({"state": "closed"})

    def action_reopen(self):
        self.write({"state": "open"})
