# -*- coding: utf-8 -*-
"""File d'intégration Odoo → Spring Boot (spécification 12 US-LFA-07 CA2, RG-TR-41).

Chaque appel (droits, suspension, réactivation, clôture, blocage marketplace) est enregistré avant d'être
envoyé. En cas d'erreur technique, il est relancé par une tâche planifiée avec un délai croissant
(1, 2, 4, 8… minutes) ; après ``logiflow.max_attempts`` échecs, ou sur un refus définitif (4xx),
il passe ``dead`` et une activité alerte l'exploitant. Les appels d'un même dossier partent dans l'ordre.
"""
import json
import logging
from datetime import timedelta

from odoo import api, fields, models
from odoo.exceptions import ValidationError

from .logiflow_spring_client import SpringApiError

_logger = logging.getLogger(__name__)

JOB_TYPES = [
    ("entitlements", "Droits d'abonnement"),
    ("suspend", "Suspension"),
    ("activate", "Réactivation"),
    ("close", "Clôture"),
    ("publish", "Publication marketplace"),
    ("block", "Blocage marketplace"),
    ("ticket_status", "Statut de ticket"),
]


class LogiflowIntegrationJob(models.Model):
    _name = "logiflow.integration.job"
    _description = "Appel en file vers Spring Boot"
    _order = "id"

    # Un appel concerne soit un dossier transporteur, soit un ticket de support (statut renvoyé à Spring Boot).
    dossier_id = fields.Many2one("logiflow.carrier.dossier", "Transporteur", ondelete="cascade", index=True)
    ticket_id = fields.Many2one("logiflow.support.ticket", "Ticket", ondelete="cascade", index=True)
    subscription_id = fields.Many2one("logiflow.subscription", "Abonnement", ondelete="set null")
    job_type = fields.Selection(JOB_TYPES, "Opération", required=True)
    payload = fields.Json("Contenu envoyé")
    payload_text = fields.Text("Contenu", compute="_compute_payload_text")
    entitlement_version = fields.Integer("Version des droits")
    state = fields.Selection([
        ("pending", "En attente"),
        ("done", "Envoyé"),
        ("dead", "Abandonné"),
    ], "Statut", default="pending", required=True, index=True)
    attempts = fields.Integer("Tentatives", default=0)
    next_attempt_date = fields.Datetime("Prochaine tentative", default=fields.Datetime.now, index=True)
    last_error = fields.Text("Dernière erreur")
    response = fields.Json("Réponse")
    done_date = fields.Datetime("Envoyé le")

    @api.depends("payload")
    def _compute_payload_text(self):
        for job in self:
            job.payload_text = json.dumps(job.payload or {}, indent=2, ensure_ascii=False)

    def _compute_display_name(self):
        labels = dict(JOB_TYPES)
        for job in self:
            target = job.dossier_id.name or job.ticket_id.name or ""
            job.display_name = "%s – %s" % (labels.get(job.job_type, job.job_type), target)

    @api.constrains("dossier_id", "ticket_id")
    def _check_target(self):
        for job in self:
            if not job.dossier_id and not job.ticket_id:
                raise ValidationError(self.env._("Un appel concerne un transporteur ou un ticket."))

    # ------------------------------------------------------------------ envoi

    @api.model
    def _max_attempts(self):
        try:
            return int(self.env["ir.config_parameter"].sudo().get_param("logiflow.max_attempts", "8"))
        except ValueError:
            return 8

    def _send(self):
        """Envoie un appel. Renvoie True si l'appel est terminé (envoyé), False sinon."""
        self.ensure_one()
        client = self.env["logiflow.spring.client"]
        if self.job_type == "ticket_status":
            try:
                result = client.update_ticket_status(self.ticket_id.name, self.payload)
            except SpringApiError as exc:
                if exc.status == 404:
                    # Spring Boot n'a peut-être pas encore relié le numéro Odoo (accusé en cours) : on réessaie.
                    exc.retryable = True
                self._record_failure(exc)
                return False
            self.write({"state": "done", "response": result, "last_error": False,
                        "done_date": fields.Datetime.now(), "attempts": self.attempts + 1})
            return True
        dossier = self.dossier_id
        if not dossier.tenant_id:
            # Le tenant n'existe pas encore (abonnement signé avant l'activation) : on attend le provisioning.
            return False
        try:
            if self.job_type == "entitlements":
                result = client.put_entitlements(dossier.tenant_id, self.payload)
            elif self.job_type == "suspend":
                result = client.suspend_tenant(dossier.tenant_id, (self.payload or {}).get("reason", "OTHER"))
            elif self.job_type == "activate":
                result = client.activate_tenant(dossier.tenant_id)
            elif self.job_type == "close":
                result = client.close_tenant(dossier.tenant_id)
            elif self.job_type == "publish":
                result = client.publish_marketplace(dossier.tenant_id)
            else:
                result = client.block_marketplace(dossier.tenant_id)
        except SpringApiError as exc:
            self._record_failure(exc)
            return False
        self.write({"state": "done", "response": result, "last_error": False,
                    "done_date": fields.Datetime.now(), "attempts": self.attempts + 1})
        dossier.last_error = False
        if self.job_type == "publish":
            # LogiSphere a confirmé : le profil est PUBLISHED, le transporteur est visible des clients.
            dossier.marketplace_status = "published"
            dossier.message_post(body=self.env._("Publication marketplace confirmée par LogiSphere (PUBLISHED)."))
        if self.job_type == "entitlements" and self.subscription_id:
            sub = self.subscription_id
            # Seule la version la plus récente fait passer l'abonnement à « Synchronisé ».
            if self.entitlement_version >= sub.entitlement_version:
                sub.with_context(logiflow_skip_publish=True).write(
                    {"sync_state": "synced", "last_sync_date": fields.Datetime.now()})
            sub.message_post(body=self.env._("Droits version %(v)s : %(outcome)s.",
                                             v=self.entitlement_version,
                                             outcome=(result or {}).get("outcome", "OK")))
        return True

    def _record_failure(self, exc):
        attempts = self.attempts + 1
        dead = not exc.retryable or attempts >= self._max_attempts()
        delay = timedelta(minutes=min(2 ** (attempts - 1), 60))
        self.write({
            "attempts": attempts,
            "last_error": str(exc),
            "state": "dead" if dead else "pending",
            "next_attempt_date": fields.Datetime.now() + delay,
        })
        if self.dossier_id:
            self.dossier_id.last_error = str(exc)
        if self.job_type == "entitlements" and self.subscription_id:
            self.subscription_id.with_context(logiflow_skip_publish=True).write({"sync_state": "failed"})
        if dead and self.job_type == "publish" and self.dossier_id.marketplace_status == "publishing":
            # Refus définitif (ex. 409 : le transporteur n'a pas demandé la publication) : retour à « Non publié »
            # pour que le bouton « Publier sur la marketplace » permette de réessayer.
            self.dossier_id.marketplace_status = "none"
        if dead:
            _logger.warning("Appel LogiFlow abandonné (%s, %s) : %s", self.job_type,
                            self.dossier_id.display_name or self.ticket_id.display_name, exc)
            (self.dossier_id or self.ticket_id).activity_schedule(
                "mail.mail_activity_data_todo",
                summary=self.env._("Synchronisation Spring Boot en échec"),
                note=self.env._("%(op)s : %(err)s", op=dict(JOB_TYPES)[self.job_type], err=exc),
                user_id=self.env.ref("base.user_admin").id,
            )

    def _process_in_order(self):
        """Envoie les appels en attente (dans l'ordre de création) ; s'arrête au premier qui n'aboutit pas."""
        now = fields.Datetime.now()
        for job in self.filtered(lambda j: j.state == "pending").sorted("id"):
            if job.next_attempt_date and job.next_attempt_date > now and job.attempts:
                break
            if not job._send():
                break

    @api.model
    def _cron_process(self):
        """Tâche planifiée : relance les appels en attente arrivés à échéance."""
        due = self.search([("state", "=", "pending"), ("next_attempt_date", "<=", fields.Datetime.now())])
        due._process_queues()
        return True

    def _process_queues(self):
        """Traite chaque file concernée (une par dossier, une par ticket), chacune dans son ordre."""
        for dossier in self.dossier_id:
            dossier.integration_job_ids._process_in_order()
        for ticket in self.filtered(lambda j: not j.dossier_id).ticket_id:
            ticket.integration_job_ids._process_in_order()

    def action_retry(self):
        """Relance manuelle (y compris d'un appel abandonné)."""
        retried = self.filtered(lambda j: j.state != "done")
        retried.write({"state": "pending", "next_attempt_date": fields.Datetime.now(), "attempts": 0})
        retried.filtered(lambda j: j.job_type == "publish" and j.dossier_id.marketplace_status == "none") \
            .dossier_id.write({"marketplace_status": "publishing"})
        self._process_queues()
        return True
