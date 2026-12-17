# -*- coding: utf-8 -*-
{
    "name": "LogiFlow – Gestion SaaS des transporteurs",
    "version": "19.0.1.0.1",
    "category": "LogiFlow",
    "summary": "Dossiers transporteurs, conformité, plans, abonnements et provisioning des tenants LogiSphere",
    "description": """
Back-office de l'exploitant LogiFlow (spécification 12) :

* dossier transporteur (DRAFT → UNDER_REVIEW → APPROVED → PROVISIONING → ACTIVE → SUSPENDED / CLOSED) ;
* documents de conformité (RC, ICE, licence, assurances, RIB, pièce du représentant) avec validation,
  refus motivé, demande de complément et suivi des expirations ;
* plans SaaS (Starter, Pro, Enterprise) et abonnements simples (Odoo Community n'a pas Subscriptions) ;
* bouton « Activer » : appel idempotent POST /internal/tenants du backend Spring Boot (provisioning_key) ;
* publication des droits d'abonnement (PUT /internal/tenants/{id}/entitlements, version croissante) ;
* suspension / réactivation / clôture, consommation des quotas, file d'intégration avec relances ;
* réception des événements Spring Boot (POST /logiflow/api/v1/events, clé partagée, inbox idempotente) :
  inscriptions, paiements, remboursements, commissions, reversements, tickets de support et demandes de
  changement de formule ; statut des tickets renvoyé à Spring Boot.
""",
    "author": "LogiFlow",
    "license": "LGPL-3",
    "depends": ["mail", "crm"],
    "data": [
        "security/logiflow_security.xml",
        "security/ir.model.access.csv",
        "data/ir_sequence_data.xml",
        "data/ir_config_parameter_data.xml",
        "data/logiflow_plan_data.xml",
        "data/ir_cron_data.xml",
        "wizard/logiflow_reason_wizard_views.xml",
        "views/logiflow_compliance_document_views.xml",
        "views/logiflow_carrier_dossier_views.xml",
        "views/logiflow_plan_views.xml",
        "views/logiflow_subscription_views.xml",
        "views/logiflow_integration_job_views.xml",
        "views/logiflow_spring_events_views.xml",
        "views/crm_lead_views.xml",
        "views/res_config_settings_views.xml",
        "views/logiflow_menus.xml",
    ],
    "application": True,
    "installable": True,
}
