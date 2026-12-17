# -*- coding: utf-8 -*-
"""Pièces du dossier de conformité d'un transporteur (spécification 12, US-LFA-03 et US-LFA-04)."""
from datetime import timedelta

from odoo import api, fields, models
from odoo.exceptions import UserError, ValidationError

DOCUMENT_TYPES = [
    ("rc", "Registre de commerce (RC)"),
    ("ice", "Identifiant commun de l'entreprise (ICE)"),
    ("transport_license", "Licence de transport"),
    ("insurance_liability", "Assurance responsabilité civile"),
    ("insurance_goods", "Assurance marchandises transportées"),
    ("rib", "RIB"),
    ("representative_id", "Pièce d'identité du représentant"),
]
# Pièces obligatoires pour soumettre puis approuver un dossier (US-LFA-03 CA1).
REQUIRED_TYPES = [code for code, _label in DOCUMENT_TYPES]
# Pièces dont l'expiration bloque l'activité (US-LFA-04 : proposition de blocage marketplace).
CRITICAL_TYPES = ("transport_license", "insurance_liability", "insurance_goods")
# Pièces qui doivent porter une date d'expiration.
EXPIRING_TYPES = CRITICAL_TYPES + ("representative_id",)


class LogiflowComplianceDocument(models.Model):
    _name = "logiflow.compliance.document"
    _description = "Document de conformité transporteur"
    _inherit = ["mail.thread"]
    _order = "dossier_id, doc_type"

    dossier_id = fields.Many2one(
        "logiflow.carrier.dossier", "Dossier", required=True, ondelete="cascade", index=True)
    doc_type = fields.Selection(DOCUMENT_TYPES, "Type", required=True, tracking=True)
    name = fields.Char("Référence / numéro", tracking=True)
    file = fields.Binary("Fichier", attachment=True)
    file_name = fields.Char("Nom du fichier")
    issue_date = fields.Date("Date d'émission")
    expiry_date = fields.Date("Date d'expiration", tracking=True)
    state = fields.Selection([
        ("pending", "À vérifier"),
        ("validated", "Validé"),
        ("refused", "Refusé"),
        ("complement", "Complément demandé"),
    ], "Statut", default="pending", required=True, tracking=True)
    refusal_reason = fields.Text("Motif du refus / du complément", tracking=True)
    reviewed_by_id = fields.Many2one("res.users", "Vérifié par", readonly=True)
    reviewed_date = fields.Datetime("Vérifié le", readonly=True)
    is_critical = fields.Boolean("Pièce critique", compute="_compute_is_critical", store=True)
    expiry_status = fields.Selection([
        ("none", "Sans expiration"),
        ("valid", "Valide"),
        ("expiring", "Expire bientôt"),
        ("expired", "Expiré"),
    ], "Échéance", compute="_compute_expiry_status")

    _one_document_per_type = models.Constraint(
        "UNIQUE(dossier_id, doc_type)", "Une seule pièce de chaque type par dossier.")

    @api.depends("doc_type")
    def _compute_is_critical(self):
        for doc in self:
            doc.is_critical = doc.doc_type in CRITICAL_TYPES

    @api.depends("expiry_date")
    def _compute_expiry_status(self):
        today = fields.Date.context_today(self)
        warning_days = self._expiry_warning_days()
        for doc in self:
            if not doc.expiry_date:
                doc.expiry_status = "none"
            elif doc.expiry_date < today:
                doc.expiry_status = "expired"
            elif doc.expiry_date <= today + timedelta(days=warning_days):
                doc.expiry_status = "expiring"
            else:
                doc.expiry_status = "valid"

    @api.model
    def _expiry_warning_days(self):
        value = self.env["ir.config_parameter"].sudo().get_param("logiflow.document_expiry_warning_days", "30")
        try:
            return int(value)
        except ValueError:
            return 30

    @api.constrains("issue_date", "expiry_date")
    def _check_dates(self):
        for doc in self:
            if doc.issue_date and doc.expiry_date and doc.expiry_date < doc.issue_date:
                raise ValidationError(self.env._("La date d'expiration précède la date d'émission."))

    # ------------------------------------------------------------------ actions de la conformité

    def _check_compliance_rights(self):
        if not self.env.user.has_group("logiflow_saas_manager.group_logiflow_compliance"):
            raise UserError(self.env._("Seule l'équipe Conformité peut vérifier les pièces."))

    @api.model
    def _file_required(self):
        """Réglage « Justificatif obligatoire » (désactivé par défaut, à activer en production)."""
        return self.env["ir.config_parameter"].sudo().get_param("logiflow.documents_file_required") == "True"

    @api.model
    def _all_documents_required(self):
        """Réglage « Toutes les pièces validées pour approuver » (désactivé par défaut, à activer en production)."""
        return self.env["ir.config_parameter"].sudo().get_param("logiflow.documents_required_for_approval") == "True"

    def action_validate(self):
        """US-LFA-03 CA2 : valider la pièce (date d'expiration obligatoire pour les pièces qui expirent)."""
        self._check_compliance_rights()
        today = fields.Date.context_today(self)
        strict = self._file_required()
        for doc in self:
            # Justificatif et date d'expiration exigés seulement si le réglage « Justificatif obligatoire »
            # est coché (Paramètres > LogiFlow) ; une pièce déjà expirée reste toujours refusée.
            if strict and not doc.file:
                raise UserError(self.env._("Joignez le fichier « %s » avant de le valider.",
                                           doc._type_label()))
            if strict and doc.doc_type in EXPIRING_TYPES and not doc.expiry_date:
                raise UserError(self.env._("Saisissez la date d'expiration de « %s ».", doc._type_label()))
            if doc.expiry_date and doc.expiry_date < today:
                raise UserError(self.env._("« %s » est déjà expiré.", doc._type_label()))
        self.write({
            "state": "validated",
            "refusal_reason": False,
            "reviewed_by_id": self.env.user.id,
            "reviewed_date": fields.Datetime.now(),
        })
        return True

    def action_refuse(self):
        """US-LFA-03 CA2 : refuser avec un motif (assistant de saisie)."""
        self._check_compliance_rights()
        return self.env["logiflow.reason.wizard"]._open(self, "refuse_document", self.env._("Refuser la pièce"))

    def action_request_complement(self):
        """US-LFA-03 CA2 : demander un complément (assistant de saisie du motif)."""
        self._check_compliance_rights()
        return self.env["logiflow.reason.wizard"]._open(
            self, "complement_document", self.env._("Demander un complément"))

    def _apply_review(self, state, reason):
        """Appelé par l'assistant : refus ou demande de complément, toujours motivé."""
        self._check_compliance_rights()
        if not (reason or "").strip():
            raise UserError(self.env._("Le motif est obligatoire."))
        self.write({
            "state": state,
            "refusal_reason": reason.strip(),
            "reviewed_by_id": self.env.user.id,
            "reviewed_date": fields.Datetime.now(),
        })
        for doc in self:
            doc.dossier_id.message_post(body=self.env._(
                "Pièce « %(doc)s » : %(state)s. Motif : %(reason)s",
                doc=doc._type_label(), state=dict(self._fields["state"].selection)[state], reason=reason.strip()))

    def _type_label(self):
        self.ensure_one()
        return dict(DOCUMENT_TYPES).get(self.doc_type, self.doc_type)

    # ------------------------------------------------------------------ revue périodique (US-LFA-04)

    @api.model
    def _cron_check_expirations(self):
        """Alerte sur les pièces qui expirent bientôt ; propose le blocage marketplace si une pièce critique a expiré."""
        today = fields.Date.context_today(self)
        limit = today + timedelta(days=self._expiry_warning_days())
        docs = self.search([
            ("state", "=", "validated"),
            ("expiry_date", "!=", False),
            ("expiry_date", "<=", limit),
            ("dossier_id.state", "in", ("approved", "provisioning", "active", "suspended")),
        ])
        activity_type = self.env.ref("mail.mail_activity_data_todo")
        for doc in docs:
            dossier = doc.dossier_id
            expired = doc.expiry_date < today
            summary = (self.env._("Pièce expirée : %s", doc._type_label()) if expired
                       else self.env._("Pièce à renouveler : %s", doc._type_label()))
            already = dossier.activity_ids.filtered(lambda a: a.summary == summary)
            if not already:
                dossier.activity_schedule(
                    activity_type_id=activity_type.id,
                    summary=summary,
                    note=self.env._("Échéance le %s.", doc.expiry_date),
                    user_id=(dossier.compliance_user_id or self.env.ref("base.user_admin")).id,
                    date_deadline=min(doc.expiry_date, limit),
                )
            if expired and doc.is_critical and dossier.marketplace_status != "blocked":
                dossier.marketplace_block_proposed = True
        return True
