# -*- coding: utf-8 -*-
"""Client HTTP de l'API interne du backend Spring Boot LogiSphere (spécification 15, §1).

Configuration (la première valeur trouvée gagne) :
* paramètres système ``logiflow.spring_base_url`` / ``logiflow.spring_api_key`` (Paramètres > LogiFlow) ;
* sinon variables d'environnement du conteneur Odoo ``LOGIFLOW_SPRING_BASE_URL`` /
  ``LOGIFLOW_INTERNAL_API_KEY`` (fournies par ``erp/.env`` via docker-compose) : la clé n'est ainsi
  jamais écrite dans le code ni dans la base.

Toutes les requêtes portent :
* l'en-tête ``X-Internal-Api-Key`` (clé partagée, paramètre système ``logiflow.spring_api_key``) ;
* l'en-tête ``X-Correlation-Id`` (RG-TR-44) pour suivre un appel dans les journaux des deux systèmes.

Les erreurs sont converties en :class:`SpringApiError`, qui distingue une erreur technique
(réseau, 5xx : on peut réessayer) d'un refus métier (4xx : réessayer ne changera rien).
"""
import json
import logging
import os
import uuid

import requests

from odoo import api, models

_logger = logging.getLogger(__name__)

DEFAULT_BASE_URL = "http://host.docker.internal:8081"
DEFAULT_TIMEOUT = 15


class SpringApiError(Exception):
    """Échec d'un appel au backend Spring Boot.

    :param status: code HTTP (``None`` si le serveur n'a pas répondu)
    :param retryable: ``True`` pour une erreur technique (réseau, 5xx, 409 de concurrence),
        ``False`` pour un refus métier définitif (400, 401, 404, 422…)
    """

    def __init__(self, message, status=None, retryable=True, body=None):
        super().__init__(message)
        self.status = status
        self.retryable = retryable
        self.body = body


class LogiflowSpringClient(models.AbstractModel):
    _name = "logiflow.spring.client"
    _description = "Client de l'API interne Spring Boot LogiSphere"

    # ------------------------------------------------------------------ configuration

    @api.model
    def _get_config(self):
        params = self.env["ir.config_parameter"].sudo()
        # Une valeur vide ou faite d'espaces dans Paramètres ne masque jamais la variable d'environnement.
        base_url = ((params.get_param("logiflow.spring_base_url") or "").strip()
                    or (os.environ.get("LOGIFLOW_SPRING_BASE_URL") or "").strip() or DEFAULT_BASE_URL).rstrip("/")
        api_key = ((params.get_param("logiflow.spring_api_key") or "").strip()
                   or (os.environ.get("LOGIFLOW_INTERNAL_API_KEY") or "").strip())
        try:
            timeout = int(params.get_param("logiflow.spring_timeout") or DEFAULT_TIMEOUT)
        except ValueError:
            timeout = DEFAULT_TIMEOUT
        return base_url, api_key, timeout

    # ------------------------------------------------------------------ appel générique

    @api.model
    def _call(self, method, path, payload=None):
        """Appelle ``method path`` et renvoie le corps JSON décodé (dict) ou ``{}``.

        :raises SpringApiError: en cas d'échec (voir ``retryable``)
        """
        base_url, api_key, timeout = self._get_config()
        if not api_key:
            raise SpringApiError(
                self.env._("La clé d'API interne Spring Boot n'est pas configurée : renseignez "
                           "LOGIFLOW_INTERNAL_API_KEY dans erp/.env (puis docker compose up -d) "
                           "ou Paramètres > LogiFlow."),
                retryable=False,
            )
        correlation_id = str(uuid.uuid4())
        headers = {
            "X-Internal-Api-Key": api_key,
            "X-Correlation-Id": correlation_id,
            "Accept": "application/json",
        }
        url = base_url + path
        _logger.info("LogiFlow → Spring %s %s (correlation %s)", method, path, correlation_id)
        try:
            response = requests.request(
                method, url, headers=headers, json=payload, timeout=timeout,
            )
        except requests.RequestException as exc:
            raise SpringApiError(
                self.env._("Backend Spring Boot injoignable (%(url)s) : %(error)s", url=url, error=exc),
                retryable=True,
            ) from exc

        body = self._decode(response)
        if response.ok:
            return body
        detail = (body or {}).get("detail") or (body or {}).get("title") or response.text[:500]
        # 5xx, délai dépassé ou limitation de débit : erreur technique, on pourra réessayer.
        # 4xx (clé invalide, tenant inconnu, référence Odoo déjà prise…) : refus définitif.
        retryable = response.status_code >= 500 or response.status_code in (408, 429)
        raise SpringApiError(
            self.env._("Spring Boot a refusé %(method)s %(path)s (HTTP %(status)s) : %(detail)s",
                       method=method, path=path, status=response.status_code, detail=detail),
            status=response.status_code,
            retryable=retryable,
            body=body,
        )

    @staticmethod
    def _decode(response):
        if not response.content:
            return {}
        try:
            return response.json()
        except (ValueError, json.JSONDecodeError):
            return {}

    # ------------------------------------------------------------------ opérations (spéc. 15 §1)

    @api.model
    def provision_tenant(self, provisioning_key, odoo_ref, name, admin_email, admin_locale="fr"):
        """POST /internal/tenants : crée tenant + carrier + invitation admin (idempotent par clé)."""
        return self._call("POST", "/internal/tenants", {
            "provisioningKey": provisioning_key,
            "odooRef": odoo_ref,
            "name": name,
            "adminEmail": admin_email,
            "adminLocale": admin_locale or "fr",
        })

    @api.model
    def list_pending_registrations(self):
        """GET /internal/tenants/pending : inscriptions faites depuis l'application Business (UNDER_REVIEW)."""
        result = self._call("GET", "/internal/tenants/pending")
        return result if isinstance(result, list) else []

    @api.model
    def approve_registration(self, tenant_id, odoo_ref):
        """POST /internal/tenants/{id}/approve : valide une inscription (le tenant devient ACTIVE)."""
        return self._call("POST", "/internal/tenants/%s/approve" % tenant_id, {"odooRef": odoo_ref})

    @api.model
    def reject_registration(self, tenant_id, reason):
        """POST /internal/tenants/{id}/reject : refuse une inscription (retour DRAFT avec motif)."""
        return self._call("POST", "/internal/tenants/%s/reject" % tenant_id, {"reason": reason})

    @api.model
    def put_entitlements(self, tenant_id, payload):
        """PUT /internal/tenants/{id}/entitlements : remplace les droits (version croissante)."""
        return self._call("PUT", "/internal/tenants/%s/entitlements" % tenant_id, payload)

    @api.model
    def suspend_tenant(self, tenant_id, reason):
        """POST /internal/tenants/{id}/suspend (rejouable)."""
        return self._call("POST", "/internal/tenants/%s/suspend" % tenant_id, {"reason": reason})

    @api.model
    def activate_tenant(self, tenant_id):
        """POST /internal/tenants/{id}/activate (rejouable)."""
        return self._call("POST", "/internal/tenants/%s/activate" % tenant_id)

    @api.model
    def close_tenant(self, tenant_id):
        """POST /internal/tenants/{id}/close (rejouable, aucune donnée supprimée)."""
        return self._call("POST", "/internal/tenants/%s/close" % tenant_id)

    @api.model
    def get_usage(self, tenant_id):
        """GET /internal/tenants/{id}/usage : consommation comparée aux quotas."""
        return self._call("GET", "/internal/tenants/%s/usage" % tenant_id)

    @api.model
    def publish_marketplace(self, tenant_id):
        """POST /internal/carriers/{id}/publish : valide le profil public, le transporteur devient visible.

        Le profil doit être en PENDING_VALIDATION (l'administrateur du transporteur a cliqué « Demander la
        publication » dans LogiSphere) et le tenant ACTIVE ; sinon Spring Boot répond 409 (non rejouable).
        """
        return self._call("POST", "/internal/carriers/%s/publish" % tenant_id)

    @api.model
    def block_marketplace(self, tenant_id):
        """POST /internal/carriers/{id}/block : retire le transporteur de la marketplace."""
        return self._call("POST", "/internal/carriers/%s/block" % tenant_id)

    @api.model
    def update_ticket_status(self, odoo_ticket_id, payload):
        """PUT /internal/support-tickets/{numéro}/status : statut du ticket (Odoo propriétaire), daté."""
        return self._call("PUT", "/internal/support-tickets/%s/status" % odoo_ticket_id, payload)
