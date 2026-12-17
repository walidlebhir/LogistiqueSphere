# -*- coding: utf-8 -*-
"""Plans SaaS vendus aux transporteurs (spécification 12, US-LFA-02) et leurs fonctionnalités."""
from odoo import api, fields, models

# Quotas transmis à Spring Boot : nom du champ Odoo → clé attendue par l'API (subscription_entitlement.quotas).
QUOTA_FIELDS = {
    "quota_users": "users",
    "quota_vehicles": "vehicles",
    "quota_shipments_monthly": "shipments_monthly",
    "quota_api_calls": "api_calls",
    "quota_ai_tokens": "ai_tokens",
}


class LogiflowPlanFeature(models.Model):
    _name = "logiflow.plan.feature"
    _description = "Fonctionnalité LogiFlow (droit technique)"
    _order = "name"

    name = fields.Char("Nom", required=True, translate=True)
    code = fields.Char(
        "Code technique", required=True,
        help="Clé envoyée à Spring Boot dans subscription_entitlement.features (ex. international, api_access).",
    )
    premium = fields.Boolean("Option premium", help="Vendue en option en plus du plan.")
    active = fields.Boolean(default=True)

    _code_unique = models.Constraint("UNIQUE(code)", "Le code d'une fonctionnalité doit être unique.")


class LogiflowPlan(models.Model):
    _name = "logiflow.plan"
    _description = "Plan SaaS LogiFlow"
    _order = "sequence, id"

    name = fields.Char("Nom", required=True, translate=True)
    code = fields.Char("Code", required=True, help="Code envoyé à Spring Boot (plan_code), ex. STARTER, PRO.")
    sequence = fields.Integer(default=10)
    active = fields.Boolean(default=True)
    currency_id = fields.Many2one(
        "res.currency", "Devise", required=True,
        default=lambda self: self.env.ref("base.MAD", raise_if_not_found=False) or self.env.company.currency_id,
    )
    monthly_price = fields.Monetary("Prix mensuel", currency_field="currency_id")
    trial_days = fields.Integer("Jours d'essai", default=0)
    feature_ids = fields.Many2many("logiflow.plan.feature", string="Fonctionnalités incluses")
    # 0 = illimité (envoyé comme null à Spring Boot).
    quota_users = fields.Integer("Utilisateurs", help="0 = illimité")
    quota_vehicles = fields.Integer("Véhicules", help="0 = illimité")
    quota_shipments_monthly = fields.Integer("Expéditions par mois", help="0 = illimité")
    quota_api_calls = fields.Integer("Appels API par mois", help="0 = illimité")
    quota_ai_tokens = fields.Integer("Jetons IA par mois", help="0 = illimité")
    subscription_count = fields.Integer(compute="_compute_subscription_count")

    _code_unique = models.Constraint("UNIQUE(code)", "Le code d'un plan doit être unique.")
    _quotas_positive = models.Constraint(
        "CHECK(quota_users >= 0 AND quota_vehicles >= 0 AND quota_shipments_monthly >= 0 "
        "AND quota_api_calls >= 0 AND quota_ai_tokens >= 0 AND trial_days >= 0)",
        "Les quotas et la période d'essai ne peuvent pas être négatifs.",
    )

    def _compute_subscription_count(self):
        counts = dict(self.env["logiflow.subscription"]._read_group(
            [("plan_id", "in", self.ids)], ["plan_id"], ["__count"]))
        for plan in self:
            plan.subscription_count = counts.get(plan, 0)

    @api.onchange("code")
    def _onchange_code(self):
        if self.code:
            self.code = self.code.strip().upper()

    def _quotas_payload(self):
        """Quotas au format attendu par Spring Boot ; 0 devient None (illimité)."""
        self.ensure_one()
        return {key: (self[field] or None) for field, key in QUOTA_FIELDS.items()}
