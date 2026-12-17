# -*- coding: utf-8 -*-
"""Lien CRM → dossier transporteur : un prospect converti devient un dossier DRAFT (US-LFA-01)."""
from odoo import fields, models
from odoo.exceptions import UserError


class CrmLead(models.Model):
    _inherit = "crm.lead"

    logiflow_dossier_ids = fields.One2many("logiflow.carrier.dossier", "lead_id", "Dossiers transporteur")
    logiflow_dossier_count = fields.Integer(compute="_compute_logiflow_dossier_count")

    def _compute_logiflow_dossier_count(self):
        for lead in self:
            lead.logiflow_dossier_count = len(lead.logiflow_dossier_ids)

    def action_create_logiflow_dossier(self):
        """Crée (ou ouvre) le dossier transporteur de l'opportunité."""
        self.ensure_one()
        if not self.env.user.has_group("logiflow_saas_manager.group_logiflow_commercial"):
            raise UserError(self.env._("Action réservée au commercial LogiFlow."))
        dossier = self.logiflow_dossier_ids[:1]
        if not dossier:
            partner = self.partner_id.commercial_partner_id if self.partner_id else False
            if not partner:
                company_name = self.partner_name or self.name
                partner = self.env["res.partner"].create({
                    "name": company_name,
                    "is_company": True,
                    "email": self.email_from,
                    "phone": self.phone,
                    "city": self.city,
                })
                self.partner_id = partner
            dossier = self.env["logiflow.carrier.dossier"].create({
                "name": partner.name,
                "partner_id": partner.id,
                "lead_id": self.id,
                "user_id": (self.user_id or self.env.user).id,
                "admin_email": self.email_from,
                "phone": self.phone,
                "city": self.city,
            })
            self.message_post(body=self.env._("Dossier transporteur %s créé.", dossier.reference))
        return {
            "type": "ir.actions.act_window",
            "res_model": "logiflow.carrier.dossier",
            "res_id": dossier.id,
            "view_mode": "form",
        }

    def action_view_logiflow_dossiers(self):
        self.ensure_one()
        return {
            "type": "ir.actions.act_window",
            "name": self.env._("Dossiers transporteur"),
            "res_model": "logiflow.carrier.dossier",
            "view_mode": "list,form",
            "domain": [("lead_id", "=", self.id)],
        }
