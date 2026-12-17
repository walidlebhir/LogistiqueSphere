# -*- coding: utf-8 -*-
"""Abonnement SaaS simple d'un transporteur (spécification 12, US-LFA-02 et US-LFA-07).

Odoo 19 Community ne contient pas l'application Subscriptions (Enterprise) : ce modèle en reprend le strict
nécessaire (plan, options premium, remise, essai, dates, délai de grâce). Toute création ou modification d'un
abonnement confirmé incrémente ``entitlement_version`` et publie les droits vers Spring Boot
(``PUT /internal/tenants/{id}/entitlements``) via la file d'intégration, avec relances en cas d'échec.
"""
from datetime import datetime, time, timedelta

from odoo import api, fields, models
from odoo.exceptions import UserError, ValidationError

SUBSCRIPTION_STATES = [
    ("draft", "Devis"),
    ("trial", "Essai"),
    ("active", "Actif"),
    ("past_due", "Impayé"),
    ("suspended", "Suspendu"),
    ("cancelled", "Résilié"),
]
# Statut envoyé à Spring Boot (EntitlementStatus).
SPRING_STATUS = {
    "trial": "TRIAL",
    "active": "ACTIVE",
    "past_due": "PAST_DUE",
    "suspended": "SUSPENDED",
    "cancelled": "CANCELLED",
}
# Champs dont la modification change les droits techniques.
ENTITLEMENT_FIELDS = {"plan_id", "option_ids", "state", "date_start", "date_end", "grace_until"}
RUNNING_STATES = ("trial", "active", "past_due", "suspended")


def _iso_utc(day):
    """Date → instant ISO-8601 UTC (minuit), format attendu par Spring Boot."""
    if not day:
        return None
    return datetime.combine(day, time.min).strftime("%Y-%m-%dT%H:%M:%SZ")


class LogiflowSubscription(models.Model):
    _name = "logiflow.subscription"
    _description = "Abonnement SaaS LogiFlow"
    _inherit = ["mail.thread", "mail.activity.mixin"]
    _order = "id desc"

    name = fields.Char("Référence", readonly=True, copy=False, default="/")
    dossier_id = fields.Many2one("logiflow.carrier.dossier", "Transporteur", required=True, index=True,
                                 ondelete="restrict", tracking=True)
    partner_id = fields.Many2one(related="dossier_id.partner_id", store=True)
    user_id = fields.Many2one("res.users", "Commercial", default=lambda self: self.env.user, tracking=True)
    plan_id = fields.Many2one("logiflow.plan", "Plan", required=True, tracking=True)
    option_ids = fields.Many2many("logiflow.plan.feature", string="Options premium",
                                  domain=[("premium", "=", True)])
    currency_id = fields.Many2one(related="plan_id.currency_id")
    discount = fields.Float("Remise (%)", tracking=True)
    monthly_amount = fields.Monetary("Montant mensuel", compute="_compute_monthly_amount",
                                     currency_field="currency_id")
    state = fields.Selection(SUBSCRIPTION_STATES, "Statut", default="draft", required=True, tracking=True,
                             copy=False, index=True)
    date_start = fields.Date("Début", tracking=True)
    trial_end = fields.Date("Fin de l'essai", readonly=True, copy=False)
    date_end = fields.Date("Fin", tracking=True)
    grace_until = fields.Date("Délai de grâce jusqu'au", tracking=True, copy=False,
                              help="En cas d'impayé, les droits restent valides jusqu'à cette date (RG-TR-43).")
    signed_date = fields.Datetime("Signé le", readonly=True, copy=False)

    # Synchronisation des droits (US-LFA-07).
    entitlement_version = fields.Integer("Version des droits", readonly=True, copy=False, default=0)
    sync_state = fields.Selection([
        ("not_sent", "Non envoyé"),
        ("pending", "En attente"),
        ("synced", "Synchronisé"),
        ("failed", "En échec"),
    ], "Synchronisation", default="not_sent", readonly=True, copy=False)
    last_sync_date = fields.Datetime("Dernière synchronisation", readonly=True, copy=False)

    _discount_range = models.Constraint("CHECK(discount >= 0 AND discount <= 100)",
                                        "La remise doit être comprise entre 0 et 100 %.")

    @api.depends("plan_id.monthly_price", "discount")
    def _compute_monthly_amount(self):
        for sub in self:
            sub.monthly_amount = (sub.plan_id.monthly_price or 0.0) * (1 - (sub.discount or 0.0) / 100.0)

    @api.constrains("date_start", "date_end")
    def _check_dates(self):
        for sub in self:
            if sub.date_start and sub.date_end and sub.date_end <= sub.date_start:
                raise ValidationError(self.env._("La date de fin doit être postérieure à la date de début."))

    @api.constrains("state", "dossier_id")
    def _check_single_running(self):
        for sub in self.filtered(lambda s: s.state in RUNNING_STATES):
            others = sub.dossier_id.subscription_ids.filtered(lambda s: s.state in RUNNING_STATES) - sub
            if others:
                raise ValidationError(self.env._(
                    "Le transporteur %s a déjà un abonnement en cours ; modifiez-le plutôt (changement de plan).",
                    sub.dossier_id.name))

    @api.model_create_multi
    def create(self, vals_list):
        for vals in vals_list:
            if vals.get("name", "/") == "/":
                vals["name"] = self.env["ir.sequence"].next_by_code("logiflow.subscription") or "/"
        subs = super().create(vals_list)
        subs.filtered(lambda s: s.state != "draft")._publish_entitlements()
        return subs

    def write(self, vals):
        result = super().write(vals)
        if ENTITLEMENT_FIELDS & set(vals) and not self.env.context.get("logiflow_skip_publish"):
            self.filtered(lambda s: s.state != "draft")._publish_entitlements()
        return result

    # ------------------------------------------------------------------ actions commerciales

    def _check_commercial_rights(self):
        if not self.env.user.has_group("logiflow_saas_manager.group_logiflow_commercial"):
            raise UserError(self.env._("Action réservée au commercial LogiFlow."))

    def action_confirm(self):
        """Signature du contrat (US-LFA-02 CA2) : le devis devient un abonnement (essai ou actif)."""
        self._check_commercial_rights()
        today = fields.Date.context_today(self)
        for sub in self:
            if sub.state != "draft":
                raise UserError(self.env._("Seul un devis peut être confirmé."))
            if sub.dossier_id.state in ("closed",):
                raise UserError(self.env._("Le transporteur est clôturé."))
            start = sub.date_start or today
            vals = {"date_start": start, "signed_date": fields.Datetime.now()}
            if sub.plan_id.trial_days:
                vals.update(state="trial", trial_end=start + timedelta(days=sub.plan_id.trial_days))
            else:
                vals["state"] = "active"
            sub.write(vals)
            sub.message_post(body=self.env._("SubscriptionChanged : contrat signé, abonnement %s.",
                                             dict(SUBSCRIPTION_STATES)[sub.state]))
        return True

    def action_set_active(self):
        """Fin d'essai payée ou régularisation d'un impayé."""
        self._check_commercial_rights()
        self.filtered(lambda s: s.state in ("trial", "past_due", "suspended")).write(
            {"state": "active", "grace_until": False})
        return True

    def action_mark_past_due(self):
        """Impayé : les droits restent valides pendant le délai de grâce (RG-TR-43)."""
        self._check_commercial_rights()
        days = int(self.env["ir.config_parameter"].sudo().get_param("logiflow.grace_days", "15") or 15)
        grace = fields.Date.context_today(self) + timedelta(days=days)
        self.filtered(lambda s: s.state in ("trial", "active")).write({"state": "past_due", "grace_until": grace})
        return True

    def action_cancel(self):
        """Résiliation : droits CANCELLED côté Spring Boot."""
        for sub in self:
            if sub.state == "cancelled":
                continue
            vals = {"state": "cancelled"}
            if not sub.date_end:
                vals["date_end"] = max(fields.Date.context_today(self), (sub.date_start or fields.Date.context_today(self)) + timedelta(days=1))
            sub.write(vals)
        return True

    def action_publish_entitlements(self):
        """Bouton « Republier les droits » : nouvelle version avec l'état actuel."""
        self._check_commercial_rights()
        self.filtered(lambda s: s.state != "draft")._publish_entitlements()
        return True

    # ------------------------------------------------------------------ droits (US-LFA-07)

    def _entitlements_payload(self):
        """Corps de PUT /internal/tenants/{id}/entitlements pour la version courante."""
        self.ensure_one()
        plan = self.plan_id
        included = plan.feature_ids | self.option_ids
        all_features = self.env["logiflow.plan.feature"].search([])
        features = {f.code: f in included for f in all_features}
        return {
            "entitlementVersion": self.entitlement_version,
            "odooSubscriptionRef": self.name,
            "planCode": (plan.code or "").strip().upper(),
            "status": SPRING_STATUS[self.state],
            "features": features,
            "quotas": plan._quotas_payload(),
            "validFrom": _iso_utc(self.date_start or fields.Date.context_today(self)),
            "validTo": _iso_utc(self.date_end),
            "graceUntil": _iso_utc(self.grace_until),
        }

    def _publish_entitlements(self):
        """Incrémente la version et place l'envoi dans la file d'intégration (envoyé dès que le tenant existe)."""
        for sub in self:
            version = sub.entitlement_version + 1
            sub.with_context(logiflow_skip_publish=True).write(
                {"entitlement_version": version, "sync_state": "pending"})
            sub.message_post(body=self.env._("EntitlementsUpdated : droits version %s à publier.", version))
            sub.dossier_id._enqueue_job("entitlements", sub._entitlements_payload(),
                                        subscription=sub, entitlement_version=version)
