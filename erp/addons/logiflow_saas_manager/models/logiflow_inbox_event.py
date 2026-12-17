# -*- coding: utf-8 -*-
"""Inbox des événements Spring Boot → Odoo (spécification 15, RG-TR-40/41/44).

Spring Boot écrit ses événements dans une outbox transactionnelle puis les envoie ici
(``POST /logiflow/api/v1/events``) « au moins une fois ». Chaque événement porte un ``eventId`` unique :

* déjà traité → aucun nouvel effet, on renvoie le résultat enregistré (``status = duplicate``) ;
* contenu invalide ou type inconnu → ``LogiflowPayloadError`` → HTTP 422, Spring le passe DEAD (alerte) ;
* erreur inattendue → HTTP 500, Spring réessaie avec backoff.

Le traitement d'un événement se fait dans un point de sauvegarde : en cas d'erreur, aucun effet partiel
ne reste, seule la ligne d'inbox (statut « Erreur » et message) est conservée pour l'exploitant.
"""
import json
import logging
import re
from decimal import Decimal, InvalidOperation

from psycopg2 import IntegrityError

from odoo import api, fields, models

_logger = logging.getLogger(__name__)

SUPPORTED_VERSION = 1
EVENT_ID_RE = re.compile(r"^[A-Za-z0-9._:-]{1,64}$")
TICKET_CATEGORIES = ("LOST", "DAMAGED", "DELAY", "PAYMENT", "SUBSCRIPTION", "OTHER")


class LogiflowPayloadError(Exception):
    """Événement refusé définitivement (contenu invalide, type ou version inconnus) → HTTP 422."""


class LogiflowInboxEvent(models.Model):
    _name = "logiflow.inbox.event"
    _description = "Événement reçu de Spring Boot"
    _order = "id desc"
    _rec_name = "event_type"

    event_id = fields.Char("Identifiant d'événement", required=True, readonly=True, index=True)
    event_type = fields.Char("Type", required=True, readonly=True, index=True)
    event_version = fields.Integer("Version", readonly=True)
    aggregate_type = fields.Char("Agrégat", readonly=True)
    aggregate_id = fields.Char("Identifiant de l'agrégat", readonly=True, index=True)
    correlation_id = fields.Char("Corrélation", readonly=True, index=True)
    occurred_date = fields.Datetime("Survenu le", readonly=True)
    payload = fields.Json("Contenu", readonly=True)
    payload_text = fields.Text("Contenu reçu", compute="_compute_texts")
    result = fields.Json("Résultat", readonly=True)
    result_text = fields.Text("Résultat renvoyé", compute="_compute_texts")
    state = fields.Selection([
        ("received", "Reçu"),
        ("done", "Traité"),
        ("error", "Erreur"),
    ], "Statut", default="received", required=True, readonly=True, index=True)
    error = fields.Text("Erreur", readonly=True)
    deliveries = fields.Integer("Réceptions", default=0, readonly=True,
                                help="Nombre de fois où Spring Boot a envoyé cet événement (renvois après coupure).")
    processed_date = fields.Datetime("Traité le", readonly=True)

    _event_id_unique = models.Constraint("UNIQUE(event_id)", "Un événement Spring Boot n'est enregistré qu'une fois.")

    @api.depends("payload", "result")
    def _compute_texts(self):
        for event in self:
            event.payload_text = json.dumps(event.payload or {}, indent=2, ensure_ascii=False)
            event.result_text = json.dumps(event.result or {}, indent=2, ensure_ascii=False)

    # ------------------------------------------------------------------ réception

    @api.model
    def _receive(self, envelope, correlation_id=None):
        """Traite une enveloppe reçue. Renvoie (code HTTP, corps JSON). Ne lève pas d'exception métier."""
        try:
            data = self._validate_envelope(envelope)
        except LogiflowPayloadError as exc:
            return 422, {"error": {"code": "INVALID_ENVELOPE", "message": str(exc)}}

        event = self.search([("event_id", "=", data["event_id"])], limit=1)
        if event.state == "done":
            # Renvoi après une coupure : aucun nouvel effet, même réponse que la première fois.
            event.deliveries += 1
            return 200, {"status": "duplicate", "eventId": event.event_id, "result": event.result or {}}
        if not event:
            try:
                with self.env.cr.savepoint():
                    event = self.create(dict(data, correlation_id=correlation_id or data.get("correlation_id")))
            except IntegrityError:
                # Deux envois simultanés du même événement : l'autre le traite, celui-ci sera renvoyé (409 = réessai).
                return 409, {"error": {"code": "CONCURRENT_DELIVERY",
                                       "message": "Événement en cours de traitement, renvoyer plus tard."}}
        event.deliveries += 1

        try:
            with self.env.cr.savepoint():
                result = event._dispatch()
        except LogiflowPayloadError as exc:
            event.write({"state": "error", "error": str(exc)})
            _logger.warning("Événement Spring Boot refusé %s (%s) : %s", event.event_id, event.event_type, exc)
            return 422, {"error": {"code": "INVALID_PAYLOAD", "message": str(exc)}}
        except Exception as exc:  # noqa: BLE001 — toute erreur inattendue doit être réessayée par Spring
            _logger.exception("Échec du traitement de l'événement Spring Boot %s (%s)", event.event_id,
                              event.event_type)
            event.write({"state": "error", "error": "%s: %s" % (type(exc).__name__, exc)})
            return 500, {"error": {"code": "PROCESSING_FAILED",
                                   "message": self.env._("Erreur interne Odoo, l'événement sera renvoyé.")}}
        event.write({"state": "done", "result": result, "error": False,
                     "processed_date": fields.Datetime.now()})
        return 200, {"status": "processed", "eventId": event.event_id, "result": result}

    @api.model
    def _validate_envelope(self, envelope):
        if not isinstance(envelope, dict):
            raise LogiflowPayloadError("Objet JSON attendu")
        event_id = envelope.get("eventId")
        event_type = envelope.get("eventType")
        payload = envelope.get("payload")
        if not isinstance(event_id, str) or not EVENT_ID_RE.match(event_id):
            raise LogiflowPayloadError("eventId absent ou invalide")
        if not isinstance(event_type, str) or not event_type:
            raise LogiflowPayloadError("eventType absent")
        if not isinstance(payload, dict):
            raise LogiflowPayloadError("payload doit être un objet JSON")
        version = envelope.get("eventVersion")
        if version != SUPPORTED_VERSION:
            raise LogiflowPayloadError("Version %s de %s non prise en charge (attendu : %s)"
                                       % (version, event_type, SUPPORTED_VERSION))
        return {
            "event_id": event_id,
            "event_type": event_type[:64],
            "event_version": version,
            "aggregate_type": str(envelope.get("aggregateType") or "")[:50],
            "aggregate_id": str(envelope.get("aggregateId") or "")[:64],
            "correlation_id": str(envelope.get("correlationId") or "")[:64] or False,
            "occurred_date": self.env["logiflow.carrier.dossier"]._parse_instant(envelope.get("occurredAt")),
            "payload": payload,
        }

    def _dispatch(self):
        """Appelle le traitement du type d'événement. Renvoie le résultat (dict JSON) renvoyé à Spring."""
        self.ensure_one()
        handler = {
            "TenantRegistered": self._handle_tenant_registration,
            "TenantResubmitted": self._handle_tenant_registration,
            "PlanChangeRequested": self._handle_plan_change,
            "PaymentCaptured": self._handle_finance,
            "RefundCompleted": self._handle_finance,
            "CommissionCalculated": self._handle_finance,
            "SettlementReconciled": self._handle_finance,
            "SupportTicketRequested": self._handle_support_ticket,
        }.get(self.event_type)
        if not handler:
            raise LogiflowPayloadError("Type d'événement inconnu : %s" % self.event_type)
        return handler(self.payload or {})

    # ------------------------------------------------------------------ traitements

    def _handle_tenant_registration(self, payload):
        tenant_id = _required(payload, "tenantId")
        dossier, outcome = self.env["logiflow.carrier.dossier"]._upsert_registration(
            tenant_id, payload.get("name"), payload.get("submittedAt"))
        return {"dossierId": dossier.id, "outcome": outcome}

    def _handle_plan_change(self, payload):
        tenant_id = _required(payload, "tenantId")
        dossier = self.env["logiflow.carrier.dossier"].with_context(active_test=False).search(
            [("tenant_id", "=", tenant_id)], limit=1)
        if not dossier:
            raise LogiflowPayloadError("Aucun dossier transporteur pour le tenant %s" % tenant_id)
        request = self.env["logiflow.plan.change.request"]._receive(dossier, payload)
        return {"planChangeRequestId": request.id, "dossierId": dossier.id}

    def _handle_finance(self, payload):
        transaction = self.env["logiflow.finance.transaction"]._receive(self.event_type, payload)
        return {"transactionId": transaction.id}

    def _handle_support_ticket(self, payload):
        ticket = self.env["logiflow.support.ticket"]._receive(payload)
        return {"odooTicketId": ticket.name}

    # ------------------------------------------------------------------ écran

    def action_reprocess(self):
        """Retraite un événement en erreur (après correction de la donnée côté Odoo)."""
        for event in self.filtered(lambda e: e.state != "done"):
            envelope = {"eventId": event.event_id, "eventType": event.event_type,
                        "eventVersion": event.event_version, "aggregateType": event.aggregate_type,
                        "aggregateId": event.aggregate_id, "payload": event.payload or {}}
            event.sudo()._receive(envelope, event.correlation_id)
        return True


# ---------------------------------------------------------------------- validation des champs

def _required(payload, key, max_len=200):
    value = payload.get(key)
    if value is None or (isinstance(value, str) and not value.strip()):
        raise LogiflowPayloadError("Champ obligatoire absent : %s" % key)
    value = str(value).strip()
    if len(value) > max_len:
        raise LogiflowPayloadError("Champ trop long : %s" % key)
    return value


def _amount(payload, key):
    """Montant décimal positif ou nul (sérialisé en nombre ou en texte par Spring Boot)."""
    raw = payload.get(key)
    try:
        value = Decimal(str(raw))
    except (InvalidOperation, ValueError, TypeError):
        raise LogiflowPayloadError("Montant invalide : %s" % key) from None
    if not value.is_finite() or value < 0:
        raise LogiflowPayloadError("Montant invalide : %s" % key)
    return float(value)
