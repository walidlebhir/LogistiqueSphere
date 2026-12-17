# -*- coding: utf-8 -*-
"""Point d'entrée HTTP des événements Spring Boot → Odoo : ``POST /logiflow/api/v1/events``.

Sécurité : pas de session Odoo (``auth="none"``) ; Spring Boot présente la clé partagée dans
``X-LogiFlow-Api-Key``, comparée en temps constant à la clé configurée (Paramètres > LogiFlow ou variable
``LOGIFLOW_INTERNAL_API_KEY``). La base Odoo est choisie par l'en-tête ``X-Odoo-Database`` si besoin.

Codes renvoyés (Spring Boot s'en sert pour décider d'un réessai) :

* 200 : traité, ou déjà traité (``status = duplicate``, même résultat) ;
* 400 : corps illisible, 413 : corps trop gros, 422 : contenu refusé → pas de réessai, alerte côté Spring ;
* 401 : clé absente ou fausse, 503 : clé non configurée côté Odoo, 409 / 500 : réessai avec backoff.
"""
import hmac
import json
import logging

from odoo import SUPERUSER_ID, http
from odoo.http import request

_logger = logging.getLogger(__name__)

MAX_BODY_BYTES = 1024 * 1024


class LogiflowEventsController(http.Controller):

    @http.route("/logiflow/api/v1/events", type="http", auth="none", methods=["POST"], csrf=False,
                save_session=False, readonly=False)
    def receive_event(self, **_kwargs):
        env = request.env(user=SUPERUSER_ID)
        _base_url, expected_key, _timeout = env["logiflow.spring.client"]._get_config()
        if not expected_key:
            return _json(503, "NOT_CONFIGURED", "Clé LOGIFLOW_INTERNAL_API_KEY non configurée dans Odoo.")
        given_key = request.httprequest.headers.get("X-LogiFlow-Api-Key") or ""
        if not hmac.compare_digest(given_key.encode(), expected_key.encode()):
            _logger.warning("Événement Spring Boot refusé : clé d'API absente ou invalide (%s)",
                            request.httprequest.remote_addr)
            return _json(401, "UNAUTHORIZED", "Clé d'API absente ou invalide.")

        if (request.httprequest.content_length or 0) > MAX_BODY_BYTES:
            return _json(413, "TOO_LARGE", "Corps de requête trop volumineux.")
        # Corps gardé en cache : Odoo peut rejouer la requête (conflit de sérialisation PostgreSQL).
        try:
            envelope = json.loads(request.httprequest.get_data(as_text=True) or "null")
        except ValueError:
            return _json(400, "INVALID_JSON", "Corps JSON illisible.")

        idempotency_key = request.httprequest.headers.get("Idempotency-Key")
        if idempotency_key and isinstance(envelope, dict) and idempotency_key != envelope.get("eventId"):
            return _json(400, "IDEMPOTENCY_MISMATCH", "Idempotency-Key différent de eventId.")

        correlation_id = (request.httprequest.headers.get("X-Correlation-Id") or "")[:64] or None
        status, body = env["logiflow.inbox.event"]._receive(envelope, correlation_id)
        response = request.make_json_response(body, status=status)
        if correlation_id:
            response.headers["X-Correlation-Id"] = correlation_id
        return response


def _json(status, code, message):
    return request.make_json_response({"error": {"code": code, "message": message}}, status=status)
