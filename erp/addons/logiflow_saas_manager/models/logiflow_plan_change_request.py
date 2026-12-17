# -*- coding: utf-8 -*-
"""Demandes de changement de formule faites par l'administrateur du transporteur (US-ADM-07).

Reçues de Spring Boot (événement PlanChangeRequested). Odoo reste décisionnaire : le commercial traite la
demande (nouvel abonnement / nouvelle version de droits, publiée vers Spring Boot) ou la refuse.
"""
from odoo import api, fields, models

from .logiflow_inbox_event import _required


class LogiflowPlanChangeRequest(models.Model):
    _name = "logiflow.plan.change.request"
    _description = "Demande de changement de formule"
    _inherit = ["mail.thread", "mail.activity.mixin"]
    _order = "requested_date desc, id desc"

    name = fields.Char("Référence", compute="_compute_name", store=True)
    request_ref = fields.Char("Identifiant Spring Boot", required=True, readonly=True, index=True)
    dossier_id = fields.Many2one("logiflow.carrier.dossier", "Transporteur", required=True, readonly=True,
                                 ondelete="cascade", index=True)
    current_plan_code = fields.Char("Formule actuelle", readonly=True)
    requested_plan_code = fields.Char("Formule demandée", required=True, readonly=True)
    requested_plan_id = fields.Many2one("logiflow.plan", "Plan demandé", readonly=True)
    comment = fields.Text("Commentaire du transporteur", readonly=True)
    requested_date = fields.Datetime("Demandé le", readonly=True)
    state = fields.Selection([
        ("new", "À traiter"),
        ("done", "Traitée"),
        ("refused", "Refusée"),
    ], "Statut", default="new", required=True, tracking=True)

    _request_unique = models.Constraint("UNIQUE(request_ref)", "Cette demande a déjà été reçue.")

    @api.depends("dossier_id.name", "requested_plan_code")
    def _compute_name(self):
        for req in self:
            req.name = "%s → %s" % (req.dossier_id.name or "", req.requested_plan_code or "")

    @api.model
    def _receive(self, dossier, payload):
        """Enregistre la demande et crée une activité pour le commercial du dossier. Idempotent."""
        request_ref = _required(payload, "requestId", 64)
        existing = self.search([("request_ref", "=", request_ref)], limit=1)
        if existing:
            return existing
        code = _required(payload, "requestedPlanCode", 30).upper()
        plan = self.env["logiflow.plan"].search([("code", "=ilike", code)], limit=1)
        request = self.create({
            "request_ref": request_ref,
            "dossier_id": dossier.id,
            "current_plan_code": payload.get("currentPlanCode") or False,
            "requested_plan_code": code,
            "requested_plan_id": plan.id or False,
            "comment": (payload.get("comment") or "")[:1000] or False,
            "requested_date": self.env["logiflow.carrier.dossier"]._parse_instant(payload.get("occurredAt")),
        })
        note = self.env._("Le transporteur demande la formule %(plan)s.", plan=plan.name or code)
        dossier.message_post(body=note)
        request.activity_schedule(
            "mail.mail_activity_data_todo",
            summary=self.env._("Demande de changement de formule"),
            note=note,
            user_id=(dossier.user_id or self.env.ref("base.user_admin")).id,
        )
        return request

    def action_done(self):
        self.write({"state": "done"})
        self.activity_feedback(["mail.mail_activity_data_todo"])

    def action_refuse(self):
        self.write({"state": "refused"})
        self.activity_unlink(["mail.mail_activity_data_todo"])

    def action_open_dossier(self):
        self.ensure_one()
        return {"type": "ir.actions.act_window", "res_model": "logiflow.carrier.dossier",
                "res_id": self.dossier_id.id, "view_mode": "form"}
