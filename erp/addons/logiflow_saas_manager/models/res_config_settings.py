# -*- coding: utf-8 -*-
"""Paramètres de connexion au backend Spring Boot (Paramètres > LogiFlow)."""
from odoo import fields, models


class ResConfigSettings(models.TransientModel):
    _inherit = "res.config.settings"

    logiflow_spring_base_url = fields.Char(
        "URL du backend Spring Boot", config_parameter="logiflow.spring_base_url",
        help="Ex. http://host.docker.internal:8081 quand Odoo tourne dans Docker et Spring Boot sur la machine.")
    logiflow_spring_api_key = fields.Char(
        "Clé d'API interne", config_parameter="logiflow.spring_api_key",
        help="Même valeur que INTERNAL_API_KEY côté Spring Boot (en-tête X-Internal-Api-Key).")
    logiflow_grace_days = fields.Integer("Délai de grâce (jours)", config_parameter="logiflow.grace_days",
                                         default=15)
    logiflow_max_attempts = fields.Integer("Tentatives d'envoi max.", config_parameter="logiflow.max_attempts",
                                           default=8)
    logiflow_document_expiry_warning_days = fields.Integer(
        "Alerte d'expiration (jours)", config_parameter="logiflow.document_expiry_warning_days", default=30)
    logiflow_documents_file_required = fields.Boolean(
        "Justificatif obligatoire", config_parameter="logiflow.documents_file_required",
        help="Exiger le fichier (et la date d'expiration) avant de valider une pièce de conformité. "
             "À activer en production.")
    logiflow_documents_required_for_approval = fields.Boolean(
        "Toutes les pièces validées pour approuver", config_parameter="logiflow.documents_required_for_approval",
        help="Exiger que les 7 pièces soient validées avant d'approuver un transporteur. À activer en production.")
