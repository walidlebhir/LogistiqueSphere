# -*- coding: utf-8 -*-
"""Assistant de saisie d'un motif (refus de pièce, complément, renvoi du dossier, suspension)."""
from odoo import api, fields, models
from odoo.exceptions import UserError

from ..models.logiflow_carrier_dossier import SUSPENSION_REASONS


class LogiflowReasonWizard(models.TransientModel):
    _name = "logiflow.reason.wizard"
    _description = "Saisie d'un motif LogiFlow"

    operation = fields.Selection([
        ("refuse_document", "Refuser la pièce"),
        ("complement_document", "Demander un complément"),
        ("send_back", "Renvoyer le dossier"),
        ("suspend", "Suspendre"),
    ], required=True, readonly=True)
    res_model = fields.Char(required=True, readonly=True)
    res_ids = fields.Json(required=True, readonly=True)
    suspension_reason = fields.Selection(SUSPENSION_REASONS, "Motif de suspension")
    reason = fields.Text("Motif / commentaire")

    @api.model
    def _open(self, records, operation, title):
        wizard = self.create({
            "operation": operation,
            "res_model": records._name,
            "res_ids": records.ids,
        })
        return {
            "type": "ir.actions.act_window",
            "name": title,
            "res_model": self._name,
            "res_id": wizard.id,
            "view_mode": "form",
            "target": "new",
        }

    def action_confirm(self):
        self.ensure_one()
        records = self.env[self.res_model].browse(self.res_ids).exists()
        if self.operation == "suspend":
            if not self.suspension_reason:
                raise UserError(self.env._("Choisissez le motif de suspension."))
            records._do_suspend(self.suspension_reason, (self.reason or "").strip() or None)
        else:
            if not (self.reason or "").strip():
                raise UserError(self.env._("Le motif est obligatoire."))
            if self.operation == "refuse_document":
                records._apply_review("refused", self.reason)
            elif self.operation == "complement_document":
                records._apply_review("complement", self.reason)
            elif self.operation == "send_back":
                records._do_send_back(self.reason.strip())
        return {"type": "ir.actions.act_window_close"}
