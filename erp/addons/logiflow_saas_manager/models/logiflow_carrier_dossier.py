# -*- coding: utf-8 -*-
"""Dossier transporteur géré par l'exploitant LogiFlow (spécification 12, §2 et §3).

Cycle de vie (identique à ``TenantStatus`` côté Spring Boot) ::

    DRAFT → UNDER_REVIEW → APPROVED → PROVISIONING → ACTIVE ⇄ SUSPENDED → CLOSED
              ↘ DRAFT (pièces refusées)                  ACTIVE → CLOSED

* DRAFT à APPROVED : pilotés uniquement dans Odoo (commercial puis conformité) ;
* PROVISIONING : bouton « Activer », appel idempotent ``POST /internal/tenants`` (clé ``provisioning_key``) ;
* ACTIVE / SUSPENDED / CLOSED : décidés dans Odoo puis synchronisés vers Spring Boot par la file d'intégration.
"""
import logging
import uuid

from markupsafe import Markup, escape

from odoo import api, fields, models
from odoo.exceptions import UserError, ValidationError

from .logiflow_compliance_document import DOCUMENT_TYPES, REQUIRED_TYPES
from .logiflow_spring_client import SpringApiError

_logger = logging.getLogger(__name__)

DOSSIER_STATES = [
    ("draft", "Brouillon"),
    ("under_review", "En vérification"),
    ("approved", "Approuvé"),
    ("provisioning", "Provisioning"),
    ("active", "Actif"),
    ("suspended", "Suspendu"),
    ("closed", "Clôturé"),
]

# Transitions autorisées (copie de TenantStatus.allowedTransitions côté Spring Boot).
ALLOWED_TRANSITIONS = {
    "draft": {"under_review"},
    "under_review": {"approved", "draft"},
    "approved": {"provisioning"},
    "provisioning": {"active"},
    "active": {"suspended", "closed"},
    "suspended": {"active", "closed"},
    "closed": set(),
}

SUSPENSION_REASONS = [
    ("UNPAID", "Impayé"),
    ("NON_COMPLIANCE", "Non-conformité"),
    ("SANCTION", "Sanction"),
    ("OTHER", "Autre"),
]


class LogiflowCarrierDossier(models.Model):
    _name = "logiflow.carrier.dossier"
    _description = "Dossier transporteur LogiFlow"
    _inherit = ["mail.thread", "mail.activity.mixin"]
    _order = "id desc"
    _rec_name = "display_name_full"

    # ------------------------------------------------------------------ identification
    reference = fields.Char("Référence", readonly=True, copy=False, default="/", index=True)
    name = fields.Char("Raison sociale", required=True, tracking=True)
    display_name_full = fields.Char(compute="_compute_display_name_full", store=True)
    partner_id = fields.Many2one("res.partner", "Société", tracking=True, domain=[("is_company", "=", True)])
    lead_id = fields.Many2one("crm.lead", "Opportunité CRM", readonly=True, copy=False)
    origin = fields.Selection([
        ("odoo", "Créé dans Odoo"),
        ("self_registration", "Inscription sur le site"),
    ], "Origine", default="odoo", required=True, readonly=True, copy=False,
        help="Inscription sur le site : le transporteur a créé son compte dans l'application Business ; "
             "son tenant existe déjà dans Spring Boot (UNDER_REVIEW) et attend la validation d'Odoo.")
    user_id = fields.Many2one(
        "res.users", "Commercial LogiFlow", default=lambda self: self.env.user, tracking=True,
        help="Responsable commercial du dossier. Il ne peut pas approuver la conformité (RG-LFA-03).")
    compliance_user_id = fields.Many2one("res.users", "Chargé de conformité", tracking=True)
    ice = fields.Char("ICE")
    rc_number = fields.Char("N° RC")
    city = fields.Char("Ville")
    phone = fields.Char("Téléphone")
    admin_email = fields.Char("Email de l'administrateur", tracking=True,
                              help="Recevra l'invitation à l'application Business après le provisioning.")
    admin_locale = fields.Selection([("fr", "Français"), ("ar", "العربية"), ("en", "English")],
                                    "Langue de l'administrateur", default="fr")

    # ------------------------------------------------------------------ cycle de vie
    state = fields.Selection(DOSSIER_STATES, "Statut", default="draft", required=True, tracking=True,
                             copy=False, index=True)
    review_note = fields.Text("Motif du dernier renvoi", readonly=True, copy=False)
    submitted_date = fields.Datetime("Soumis le", readonly=True, copy=False)
    approved_by_id = fields.Many2one("res.users", "Approuvé par", readonly=True, copy=False)
    approved_date = fields.Datetime("Approuvé le", readonly=True, copy=False)
    suspension_reason = fields.Selection(SUSPENSION_REASONS, "Motif de suspension", readonly=True,
                                         copy=False, tracking=True)
    closed_date = fields.Datetime("Clôturé le", readonly=True, copy=False)

    # ------------------------------------------------------------------ conformité
    document_ids = fields.One2many("logiflow.compliance.document", "dossier_id", "Pièces")
    document_count = fields.Integer(compute="_compute_document_stats")
    documents_validated_count = fields.Integer("Pièces validées", compute="_compute_document_stats")
    missing_document_labels = fields.Char("Pièces manquantes", compute="_compute_document_stats")
    marketplace_status = fields.Selection([
        ("none", "Non publié"),
        ("publishing", "Publication en cours"),
        ("published", "Publié"),
        ("blocked", "Bloqué"),
    ], "Marketplace", default="none", tracking=True, copy=False)
    marketplace_block_proposed = fields.Boolean(
        "Blocage marketplace proposé", copy=False, tracking=True,
        help="Une pièce critique (licence, assurance) a expiré (US-LFA-04).")

    # ------------------------------------------------------------------ abonnement
    subscription_ids = fields.One2many("logiflow.subscription", "dossier_id", "Abonnements")
    current_subscription_id = fields.Many2one(
        "logiflow.subscription", "Abonnement en cours", compute="_compute_current_subscription")
    has_running_subscription = fields.Boolean(compute="_compute_current_subscription")

    # ------------------------------------------------------------------ provisioning (Spring Boot)
    provisioning_key = fields.Char("Clé de provisioning", readonly=True, copy=False,
                                   help="Clé d'idempotence envoyée à POST /internal/tenants (RG-LFA-02).")
    tenant_id = fields.Char("Tenant Spring Boot", readonly=True, copy=False, index=True,
                            help="Identifiant (UUID) du tenant créé dans Spring Boot.")
    provisioned_date = fields.Datetime("Provisionné le", readonly=True, copy=False)
    last_error = fields.Text("Dernière erreur d'intégration", readonly=True, copy=False)
    integration_job_ids = fields.One2many("logiflow.integration.job", "dossier_id", "File d'intégration")
    integration_job_pending_count = fields.Integer(compute="_compute_integration_job_pending_count")
    usage_html = fields.Html("Consommation", readonly=True, sanitize=True, copy=False)
    usage_date = fields.Datetime("Consommation lue le", readonly=True, copy=False)

    _reference_unique = models.Constraint("UNIQUE(reference)", "La référence du dossier doit être unique.")
    _provisioning_key_unique = models.Constraint(
        "UNIQUE(provisioning_key)", "La clé de provisioning doit être unique.")
    _tenant_unique = models.Constraint("UNIQUE(tenant_id)", "Ce tenant est déjà rattaché à un autre dossier.")

    # ------------------------------------------------------------------ calculs

    @api.depends("reference", "name")
    def _compute_display_name_full(self):
        for dossier in self:
            dossier.display_name_full = ("%s – %s" % (dossier.reference, dossier.name)
                                         if dossier.reference and dossier.reference != "/" else dossier.name)

    @api.depends("document_ids.state", "document_ids.file", "document_ids.doc_type")
    def _compute_document_stats(self):
        labels = dict(DOCUMENT_TYPES)
        for dossier in self:
            provided = set(dossier.document_ids.filtered("file").mapped("doc_type"))
            dossier.document_count = len(dossier.document_ids)
            dossier.documents_validated_count = len(dossier.document_ids.filtered(lambda d: d.state == "validated"))
            missing = [labels[t] for t in REQUIRED_TYPES if t not in provided]
            dossier.missing_document_labels = ", ".join(missing)

    @api.depends("subscription_ids.state")
    def _compute_current_subscription(self):
        for dossier in self:
            running = dossier.subscription_ids.filtered(lambda s: s.state in ("trial", "active", "past_due", "suspended"))
            dossier.current_subscription_id = running[:1]
            dossier.has_running_subscription = bool(
                dossier.subscription_ids.filtered(lambda s: s.state in ("trial", "active")))

    @api.depends("integration_job_ids.state")
    def _compute_integration_job_pending_count(self):
        for dossier in self:
            dossier.integration_job_pending_count = len(
                dossier.integration_job_ids.filtered(lambda j: j.state in ("pending", "dead")))

    # ------------------------------------------------------------------ création

    @api.model_create_multi
    def create(self, vals_list):
        for vals in vals_list:
            if vals.get("reference", "/") == "/":
                vals["reference"] = self.env["ir.sequence"].next_by_code("logiflow.carrier.dossier") or "/"
        dossiers = super().create(vals_list)
        # Une ligne par pièce attendue : la conformité voit immédiatement ce qui manque.
        for dossier in dossiers:
            existing = set(dossier.document_ids.mapped("doc_type"))
            self.env["logiflow.compliance.document"].create([
                {"dossier_id": dossier.id, "doc_type": doc_type}
                for doc_type in REQUIRED_TYPES if doc_type not in existing
            ])
        return dossiers

    def write(self, vals):
        if "state" in vals:
            # Les changements d'état passent par les boutons (_set_state), jamais par une écriture directe.
            for dossier in self:
                dossier._check_transition(vals["state"])
        return super().write(vals)

    # ------------------------------------------------------------------ outils

    def _check_transition(self, target):
        self.ensure_one()
        if self.state == target:
            return
        if target not in ALLOWED_TRANSITIONS[self.state]:
            states = dict(DOSSIER_STATES)
            raise UserError(self.env._("Transition interdite : %(src)s → %(dst)s.",
                                       src=states[self.state], dst=states[target]))

    def _require_group(self, xml_id, role_label):
        if not self.env.user.has_group(xml_id):
            raise UserError(self.env._("Action réservée au rôle « %s ».", role_label))

    def _odoo_ref(self):
        """Référence envoyée à Spring Boot (odoo_ref, 50 caractères max)."""
        self.ensure_one()
        return self.reference

    # ------------------------------------------------------------------ commercial / dossier

    def action_submit(self):
        """DRAFT → UNDER_REVIEW : toutes les pièces obligatoires sont jointes (US-LFA-03 CA1)."""
        for dossier in self:
            if dossier.origin == "self_registration":
                raise UserError(self.env._(
                    "Ce transporteur s'est inscrit sur le site : il corrige et resoumet son dossier depuis "
                    "l'application Business ; il reviendra ici automatiquement."))
            # Pièces manquantes bloquantes seulement si le justificatif est obligatoire (Paramètres > LogiFlow).
            if dossier.missing_document_labels and self.env["logiflow.compliance.document"]._file_required():
                raise UserError(self.env._("Pièces manquantes : %s", dossier.missing_document_labels))
            if not dossier.admin_email:
                raise UserError(self.env._("Renseignez l'email de l'administrateur du transporteur."))
            # Une pièce refusée et remplacée repart en vérification.
            dossier.document_ids.filtered(lambda d: d.state in ("refused", "complement")).write(
                {"state": "pending"})
            dossier.write({"state": "under_review", "submitted_date": fields.Datetime.now(), "review_note": False})
            dossier.message_post(body=self.env._("Dossier soumis à la conformité."))
        return True

    # ------------------------------------------------------------------ conformité

    def action_send_back(self):
        """UNDER_REVIEW → DRAFT avec motif (pièces refusées)."""
        self._require_group("logiflow_saas_manager.group_logiflow_compliance", self.env._("Conformité"))
        return self.env["logiflow.reason.wizard"]._open(self, "send_back", self.env._("Renvoyer le dossier"))

    def _do_send_back(self, reason):
        self._require_group("logiflow_saas_manager.group_logiflow_compliance", self.env._("Conformité"))
        for dossier in self:
            if dossier.origin == "self_registration" and dossier.tenant_id:
                # Le refus est envoyé tout de suite : le transporteur voit le motif dans l'application.
                try:
                    self.env["logiflow.spring.client"].reject_registration(dossier.tenant_id, reason)
                except SpringApiError as exc:
                    raise UserError(str(exc)) from exc
            dossier.write({"state": "draft", "review_note": reason})
            dossier.message_post(body=self.env._("Dossier renvoyé au transporteur : %s", reason))

    def action_approve(self):
        """UNDER_REVIEW → APPROVED (US-LFA-03 CA3), événement CarrierApproved.

        RG-LFA-03 : le commercial responsable du dossier ne peut pas approuver sa conformité.
        """
        self._require_group("logiflow_saas_manager.group_logiflow_compliance", self.env._("Conformité"))
        today = fields.Date.context_today(self)
        for dossier in self:
            if dossier.user_id == self.env.user:
                raise UserError(self.env._(
                    "Séparation des tâches (RG-LFA-03) : vous êtes le commercial de ce dossier, "
                    "un autre membre de la conformité doit l'approuver."))
            # Les 7 pièces validées ne sont exigées que si le réglage correspondant est coché ;
            # une pièce refusée ou expirée bloque toujours l'approbation.
            if self.env["logiflow.compliance.document"]._all_documents_required():
                not_valid = dossier.document_ids.filtered(lambda d: d.state != "validated")
            else:
                not_valid = dossier.document_ids.filtered(lambda d: d.state == "refused")
            if not_valid:
                raise UserError(self.env._("Pièces non validées : %s",
                                           ", ".join(d._type_label() for d in not_valid)))
            expired = dossier.document_ids.filtered(lambda d: d.expiry_date and d.expiry_date < today)
            if expired:
                raise UserError(self.env._("Pièces expirées : %s", ", ".join(d._type_label() for d in expired)))
            dossier.write({
                "state": "approved",
                "approved_by_id": self.env.user.id,
                "approved_date": fields.Datetime.now(),
            })
            dossier.message_post(body=self.env._("CarrierApproved : dossier conforme, approuvé par %s.",
                                                 self.env.user.name))
        return True

    # ------------------------------------------------------------------ super administrateur : provisioning

    def action_activate(self):
        """« Activer » / « Relancer » (US-LFA-06).

        APPROVED → PROVISIONING puis appel ``POST /internal/tenants``. En cas d'échec technique, le dossier
        reste en PROVISIONING avec l'erreur et le bouton « Relancer » rappelle avec **la même clé** : Spring Boot
        renvoie alors le tenant déjà créé, sans doublon (US-SYS-01).
        """
        self._require_group("logiflow_saas_manager.group_logiflow_admin", self.env._("Super administrateur"))
        self.ensure_one()
        dossier = self
        if dossier.state not in ("approved", "provisioning"):
            raise UserError(self.env._("Seul un dossier approuvé peut être activé."))
        if not dossier.has_running_subscription:
            raise UserError(self.env._("Le dossier doit avoir un abonnement actif ou en essai (contrat signé)."))
        self_registered = dossier.origin == "self_registration" and dossier.tenant_id
        if not dossier.admin_email and not self_registered:
            raise UserError(self.env._("Renseignez l'email de l'administrateur du transporteur."))
        vals = {"state": "provisioning"}
        if not dossier.provisioning_key and not self_registered:
            vals["provisioning_key"] = str(uuid.uuid4())
        dossier.write(vals)

        client = self.env["logiflow.spring.client"]
        try:
            if self_registered:
                # Le tenant existe déjà (inscription sur le site) : on le valide (idempotent par odooRef).
                result = client.approve_registration(dossier.tenant_id, dossier._odoo_ref())
            else:
                result = client.provision_tenant(
                    dossier.provisioning_key, dossier._odoo_ref(), dossier.name,
                    dossier.admin_email, dossier.admin_locale)
        except SpringApiError as exc:
            # Le statut reste PROVISIONING (US-LFA-06 CA3) : on enregistre l'erreur sans annuler la transaction.
            dossier.last_error = str(exc)
            dossier.message_post(body=self.env._("Échec du provisioning : %s", exc))
            return self._notify(self.env._("Provisioning en échec"), str(exc), "danger")

        tenant_id = result.get("id")
        if not tenant_id:
            dossier.last_error = self.env._("Réponse de Spring Boot sans identifiant de tenant : %s", result)
            return self._notify(self.env._("Provisioning en échec"), dossier.last_error, "danger")
        dossier.write({
            "tenant_id": tenant_id,
            "state": "active",
            "provisioned_date": fields.Datetime.now(),
            "last_error": False,
        })
        if self_registered:
            dossier.message_post(body=self.env._(
                "TenantProvisioned : inscription validée, tenant %s actif dans Spring Boot.", tenant_id))
        else:
            dossier.message_post(body=self.env._(
                "TenantProvisioned : tenant %(tenant)s créé dans Spring Boot, invitation envoyée à %(email)s.",
                tenant=tenant_id, email=dossier.admin_email))
        # Les droits de l'abonnement attendaient le tenant : on les envoie maintenant.
        dossier._process_integration_jobs()
        return self._notify(self.env._("Transporteur activé"),
                            self.env._("Tenant %s créé dans LogiSphere.", tenant_id), "success")

    # ------------------------------------------------------------------ suspension / réactivation / clôture

    def action_suspend(self):
        """US-LFA-08 CA1 : suspendre avec un motif (assistant)."""
        self._require_group("logiflow_saas_manager.group_logiflow_admin", self.env._("Super administrateur"))
        return self.env["logiflow.reason.wizard"]._open(self, "suspend", self.env._("Suspendre le transporteur"))

    def _do_suspend(self, reason, note=None):
        self._require_group("logiflow_saas_manager.group_logiflow_admin", self.env._("Super administrateur"))
        for dossier in self:
            dossier.write({"state": "suspended", "suspension_reason": reason})
            dossier.message_post(body=self.env._(
                "TenantSuspended (%(reason)s)%(note)s. Nouvelles réservations bloquées, expéditions en cours "
                "maintenues.", reason=dict(SUSPENSION_REASONS)[reason], note=(" : " + note) if note else ""))
            dossier._enqueue_job("suspend", {"reason": reason})
        return True

    def action_reactivate(self):
        """US-LFA-08 CA2 : régularisation → ACTIVE."""
        self._require_group("logiflow_saas_manager.group_logiflow_admin", self.env._("Super administrateur"))
        for dossier in self:
            if dossier.state != "suspended":
                raise UserError(self.env._("Seul un transporteur suspendu peut être réactivé."))
            dossier.write({"state": "active", "suspension_reason": False})
            dossier.message_post(body=self.env._("TenantReactivated : transporteur réactivé."))
            dossier._enqueue_job("activate", {})
        return True

    def action_close(self):
        """US-LFA-08 CA3 : clôture (résiliation). Les données restent conservées côté Spring Boot."""
        self._require_group("logiflow_saas_manager.group_logiflow_admin", self.env._("Super administrateur"))
        for dossier in self:
            if dossier.state not in ("active", "suspended"):
                raise UserError(self.env._("Seul un transporteur actif ou suspendu peut être clôturé."))
            dossier.write({"state": "closed", "closed_date": fields.Datetime.now()})
            dossier.subscription_ids.filtered(lambda s: s.state not in ("cancelled", "draft")).action_cancel()
            dossier.message_post(body=self.env._(
                "Transporteur clôturé. Prévoir l'export des données remis au transporteur (conservation légale)."))
            dossier._enqueue_job("close", {})
        return True

    def action_publish_marketplace(self):
        """Valider la publication du profil public : le transporteur apparaît sur la marketplace (spec 04 CA2).

        Prérequis côté LogiSphere : l'administrateur du transporteur a complété son profil (description, contact,
        zone, agence ou hub) et cliqué « Demander la publication » (profil PENDING_VALIDATION). Sinon l'appel
        est refusé (409) et l'erreur apparaît sur l'appel en file.
        """
        self._require_group("logiflow_saas_manager.group_logiflow_compliance", self.env._("Conformité"))
        for dossier in self:
            if not dossier.tenant_id or dossier.state != "active":
                raise UserError(self.env._("Seul un transporteur actif dans LogiSphere peut être publié."))
            if dossier.marketplace_status != "none":
                raise UserError(self.env._("Ce transporteur est déjà publié, en cours de publication ou bloqué."))
            # « Publié » n'est affiché qu'après la confirmation de LogiSphere (voir logiflow.integration.job._send) ;
            # si LogiSphere refuse définitivement, le dossier revient à « Non publié » et le bouton réapparaît.
            dossier.write({"marketplace_status": "publishing", "last_error": False})
            dossier.message_post(body=self.env._("Publication marketplace demandée à LogiSphere."))
            dossier._enqueue_job("publish", {})
        return True

    def action_block_marketplace(self):
        """US-LFA-04 : bloquer le transporteur sur la marketplace (pièce critique expirée, sanction)."""
        self._require_group("logiflow_saas_manager.group_logiflow_compliance", self.env._("Conformité"))
        for dossier in self:
            if not dossier.tenant_id:
                raise UserError(self.env._("Le transporteur n'a pas encore de tenant dans LogiSphere."))
            dossier.write({"marketplace_status": "blocked", "marketplace_block_proposed": False})
            dossier.message_post(body=self.env._("Blocage marketplace demandé (marketplace_status = BLOCKED)."))
            dossier._enqueue_job("block", {})
        return True

    # ------------------------------------------------------------------ consommation (US-LFA-11)

    def action_refresh_usage(self):
        self.ensure_one()
        if not self.tenant_id:
            raise UserError(self.env._("Le transporteur n'a pas encore de tenant dans LogiSphere."))
        try:
            usage = self.env["logiflow.spring.client"].get_usage(self.tenant_id)
        except SpringApiError as exc:
            raise UserError(str(exc)) from exc
        self.write({"usage_html": self._render_usage(usage), "usage_date": fields.Datetime.now()})
        return True

    def _render_usage(self, usage):
        """Tableau HTML des jauges : agrégats uniquement (RG-LFA-04)."""
        labels = {
            "USERS": self.env._("Utilisateurs"), "VEHICLES": self.env._("Véhicules"),
            "SHIPMENTS": self.env._("Expéditions du mois"), "API_CALLS": self.env._("Appels API"),
            "AI_TOKENS": self.env._("Jetons IA"),
        }
        rows = Markup()
        for quota in usage.get("quotas", []):
            limit = quota.get("limit")
            rows += Markup("<tr><td>%s</td><td class='text-end'>%s</td><td class='text-end'>%s</td>"
                           "<td class='text-end'>%s %%</td></tr>") % (
                labels.get(quota.get("metric"), quota.get("metric")), quota.get("used", 0),
                self.env._("illimité") if limit is None else limit, quota.get("percentUsed", 0))
        header = Markup("<p>%s <b>%s</b> (%s %s)</p>") % (
            self.env._("Plan"), escape(usage.get("planCode") or "-"),
            self.env._("version des droits"), usage.get("entitlementVersion") or "-")
        return header + Markup(
            "<table class='table table-sm'><thead><tr><th>%s</th><th class='text-end'>%s</th>"
            "<th class='text-end'>%s</th><th class='text-end'>%%</th></tr></thead><tbody>%s</tbody></table>"
        ) % (self.env._("Métrique"), self.env._("Consommé"), self.env._("Limite"), rows)

    # ------------------------------------------------------------------ file d'intégration

    def _enqueue_job(self, job_type, payload, subscription=None, entitlement_version=0):
        """Ajoute un appel à la file d'intégration et tente de l'envoyer tout de suite."""
        self.ensure_one()
        job = self.env["logiflow.integration.job"].sudo().create({
            "dossier_id": self.id,
            "job_type": job_type,
            "payload": payload,
            "subscription_id": subscription.id if subscription else False,
            "entitlement_version": entitlement_version,
        })
        self._process_integration_jobs()
        return job

    def _process_integration_jobs(self):
        """Envoie dans l'ordre les appels en attente de ces dossiers (s'arrête au premier échec)."""
        for dossier in self:
            dossier.integration_job_ids.sudo()._process_in_order()

    # ------------------------------------------------------------------ inscriptions du site

    def action_sync_registrations(self):
        """Bouton « Synchroniser les inscriptions » : importe les comptes créés sur le site.

        Pas de ``@api.model`` : le bouton d'en-tête de liste envoie les identifiants sélectionnés (souvent
        aucun) ; la méthode les ignore et travaille sur le modèle.
        """
        self = self.browse()
        if not self.env.user.has_group("logiflow_saas_manager.group_logiflow_commercial") and \
                not self.env.user.has_group("logiflow_saas_manager.group_logiflow_compliance"):
            raise UserError(self.env._("Action réservée aux équipes LogiFlow."))
        try:
            created, resubmitted = self.sudo()._sync_pending_registrations()
        except SpringApiError as exc:
            return self._notify(self.env._("Synchronisation impossible"), str(exc), "danger")
        return self._notify(
            self.env._("Inscriptions synchronisées"),
            self.env._("%(new)s nouveau(x) dossier(s), %(again)s dossier(s) resoumis.",
                       new=created, again=resubmitted),
            "success")

    @api.model
    def _cron_sync_registrations(self):
        """Tâche planifiée : importe les inscriptions en attente (une erreur réseau est seulement journalisée)."""
        try:
            self._sync_pending_registrations()
        except SpringApiError as exc:
            _logger.warning("Synchronisation des inscriptions LogiFlow impossible : %s", exc)
        return True

    @api.model
    def _sync_pending_registrations(self):
        """Lit GET /internal/tenants/pending et crée ou remet en vérification les dossiers correspondants.

        Idempotent : un tenant déjà connu (même tenant_id) n'est jamais importé deux fois.
        Renvoie (nombre de dossiers créés, nombre de dossiers resoumis).
        """
        created = resubmitted = 0
        for registration in self.env["logiflow.spring.client"].list_pending_registrations():
            if registration.get("status") != "UNDER_REVIEW":
                continue
            _dossier, outcome = self._upsert_registration(
                registration.get("id"), registration.get("name"), registration.get("submittedAt"))
            created += outcome == "created"
            resubmitted += outcome == "resubmitted"
        return created, resubmitted

    @api.model
    def _upsert_registration(self, tenant_id, name, submitted_at):
        """Crée le dossier d'une inscription du site, ou le remet en vérification s'il a été resoumis.

        Utilisé par la synchronisation (lecture des inscriptions en attente) et par la réception des
        événements Spring Boot (TenantRegistered / TenantResubmitted). Idempotent par ``tenant_id`` :
        renvoie (dossier, « created » | « resubmitted » | « unchanged »).
        """
        if not tenant_id:
            return self.browse(), "unchanged"
        submitted = self._parse_instant(submitted_at)
        dossier = self.with_context(active_test=False).search([("tenant_id", "=", tenant_id)], limit=1)
        if not dossier:
            dossier = self.create({
                "name": name or tenant_id,
                "origin": "self_registration",
                "tenant_id": tenant_id,
                "state": "under_review",
                "submitted_date": submitted,
                "user_id": False,
            })
            dossier.message_post(body=self.env._(
                "Inscription reçue depuis le site LogiSphere (tenant %s). Ajoutez les pièces de conformité "
                "reçues du transporteur puis validez-les.", tenant_id))
            return dossier, "created"
        if dossier.state == "draft":
            # Le transporteur a corrigé puis resoumis son dossier depuis l'application Business.
            dossier.write({"state": "under_review", "submitted_date": submitted, "name": name or dossier.name})
            dossier.message_post(body=self.env._("Dossier resoumis par le transporteur."))
            return dossier, "resubmitted"
        return dossier, "unchanged"

    @staticmethod
    def _parse_instant(value):
        """« 2026-12-16T10:00:00.123Z » → datetime naïf UTC (format Odoo)."""
        if not value:
            return fields.Datetime.now()
        try:
            from datetime import datetime, timezone
            parsed = datetime.fromisoformat(value.replace("Z", "+00:00"))
            return parsed.astimezone(timezone.utc).replace(tzinfo=None, microsecond=0)
        except ValueError:
            return fields.Datetime.now()

    # ------------------------------------------------------------------ navigation

    def action_view_documents(self):
        self.ensure_one()
        return {
            "type": "ir.actions.act_window",
            "name": self.env._("Pièces"),
            "res_model": "logiflow.compliance.document",
            "view_mode": "list,form",
            "domain": [("dossier_id", "=", self.id)],
            "context": {"default_dossier_id": self.id},
        }

    def action_view_subscriptions(self):
        self.ensure_one()
        return {
            "type": "ir.actions.act_window",
            "name": self.env._("Abonnements"),
            "res_model": "logiflow.subscription",
            "view_mode": "list,form",
            "domain": [("dossier_id", "=", self.id)],
            "context": {"default_dossier_id": self.id},
        }

    def action_view_jobs(self):
        self.ensure_one()
        return {
            "type": "ir.actions.act_window",
            "name": self.env._("File d'intégration"),
            "res_model": "logiflow.integration.job",
            "view_mode": "list,form",
            "domain": [("dossier_id", "=", self.id)],
        }

    @api.model
    def _notify(self, title, message, kind):
        return {
            "type": "ir.actions.client",
            "tag": "display_notification",
            "params": {
                "title": title,
                "message": message,
                "type": kind,
                "sticky": kind == "danger",
                "next": {"type": "ir.actions.client", "tag": "soft_reload"},
            },
        }

    @api.constrains("admin_email")
    def _check_admin_email(self):
        for dossier in self:
            if dossier.admin_email and "@" not in dossier.admin_email:
                raise ValidationError(self.env._("Email de l'administrateur invalide."))
