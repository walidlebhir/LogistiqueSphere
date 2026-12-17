# -*- coding: utf-8 -*-
"""Tests du cycle transporteur et du contrat Odoo → Spring Boot (spécifications 12 et 15).

Le backend Spring Boot est remplacé par un faux serveur en mémoire (``FakeSpring``) qui applique les mêmes
règles d'idempotence que le vrai : même ``provisioningKey`` → même tenant ; version de droits ancienne ignorée.
"""
import uuid
from contextlib import contextmanager
from datetime import date, timedelta
from unittest.mock import patch

from odoo import fields
from odoo.exceptions import UserError, ValidationError
from odoo.tests import TransactionCase, new_test_user, tagged

from odoo.addons.logiflow_saas_manager.models.logiflow_compliance_document import REQUIRED_TYPES

CLIENT = "odoo.addons.logiflow_saas_manager.models.logiflow_spring_client.requests.request"
PDF = "JVBERi0xLjQK"  # « %PDF-1.4 » en base64


class FakeResponse:
    def __init__(self, status, body):
        self.status_code = status
        self._body = body
        self.ok = 200 <= status < 300
        self.content = b"{}" if body is not None else b""
        self.text = str(body)

    def json(self):
        return self._body


class FakeSpring:
    """Faux backend : mémorise les appels et applique l'idempotence de l'API interne."""

    def __init__(self):
        self.calls = []
        self.tenants_by_key = {}
        self.entitlement_versions = {}
        self.down = False
        self.pending = []

    def __call__(self, method, url, headers=None, json=None, timeout=None):
        path = url.split("8081", 1)[-1] if "8081" in url else url
        self.calls.append((method, path, json, headers))
        if self.down:
            import requests
            raise requests.ConnectionError("connexion refusée")
        if method == "POST" and path == "/internal/tenants":
            tenant = self.tenants_by_key.setdefault(json["provisioningKey"], str(uuid.uuid4()))
            return FakeResponse(200, {"id": tenant, "status": "ACTIVE", "odooRef": json["odooRef"]})
        if method == "PUT" and path.endswith("/entitlements"):
            tenant = path.split("/")[3]
            current = self.entitlement_versions.get(tenant, 0)
            version = json["entitlementVersion"]
            if version > current:
                self.entitlement_versions[tenant] = version
                outcome = "APPLIED"
            else:
                outcome = "ALREADY_APPLIED" if version == current else "STALE_IGNORED"
            return FakeResponse(200, {"tenantId": tenant, "outcome": outcome, "receivedVersion": version,
                                      "currentVersion": max(current, version)})
        if method == "GET" and path == "/internal/tenants/pending":
            return FakeResponse(200, [r for r in self.pending if r["status"] == "UNDER_REVIEW"])
        if method == "POST" and path.split("/")[-1] in ("approve", "reject"):
            tenant = path.split("/")[3]
            registration = next(r for r in self.pending if r["id"] == tenant)
            if registration["status"] != "UNDER_REVIEW":
                return FakeResponse(409, {"detail": "Transition interdite"})
            registration["status"] = "ACTIVE" if path.endswith("approve") else "DRAFT"
            return FakeResponse(200, dict(registration, odooRef=(json or {}).get("odooRef")))
        if method == "GET" and path.endswith("/usage"):
            return FakeResponse(200, {"planCode": "PRO", "entitlementVersion": 1, "quotas": [
                {"metric": "VEHICLES", "used": 3, "limit": 30, "percentUsed": 10}]})
        if method == "POST" and path.endswith("/publish") and getattr(self, "refuse_publish", False):
            return FakeResponse(409, {"detail": "Transition interdite pour MarketplaceStatus : HIDDEN -> PUBLISHED"})
        if method == "POST" and path.split("/")[-1] in ("suspend", "activate", "close", "block", "publish"):
            return FakeResponse(200, {"status": path.split("/")[-1].upper()})
        return FakeResponse(404, {"detail": "inconnu"})

    def paths(self, method=None):
        return [p for m, p, _j, _h in self.calls if method is None or m == method]


@tagged("post_install", "-at_install", "logiflow")
class TestCarrierLifecycle(TransactionCase):

    @classmethod
    def setUpClass(cls):
        super().setUpClass()
        cls.env["ir.config_parameter"].sudo().set_param("logiflow.spring_base_url", "http://spring.test:8081")
        cls.env["ir.config_parameter"].sudo().set_param("logiflow.spring_api_key", "cle-de-test-0123456789-abcdefghij")
        # Mode strict (production) : justificatif obligatoire et 7 pièces validées avant approbation.
        cls.env["ir.config_parameter"].sudo().set_param("logiflow.documents_file_required", "True")
        cls.env["ir.config_parameter"].sudo().set_param("logiflow.documents_required_for_approval", "True")
        cls.commercial = new_test_user(cls.env, "commercial.lf", groups="logiflow_saas_manager.group_logiflow_commercial")
        cls.compliance = new_test_user(cls.env, "conformite.lf", groups="logiflow_saas_manager.group_logiflow_compliance")
        cls.admin = new_test_user(cls.env, "superadmin.lf", groups="logiflow_saas_manager.group_logiflow_admin")
        cls.plan = cls.env.ref("logiflow_saas_manager.plan_pro")

    def setUp(self):
        super().setUp()
        self.spring = FakeSpring()
        patcher = patch(CLIENT, side_effect=self.spring)
        patcher.start()
        self.addCleanup(patcher.stop)

    # ------------------------------------------------------------------ outils

    def _dossier(self):
        dossier = self.env["logiflow.carrier.dossier"].with_user(self.commercial).create({
            "name": "Atlas Transport SARL",
            "admin_email": "admin@atlas.test",
            "ice": "001234567000089",
        })
        for doc in dossier.document_ids:
            doc.write({"file": PDF, "file_name": "%s.pdf" % doc.doc_type, "name": doc.doc_type.upper(),
                       "expiry_date": date.today() + timedelta(days=365)})
        return dossier

    def _approved_dossier(self):
        dossier = self._dossier()
        dossier.action_submit()
        dossier.document_ids.with_user(self.compliance).action_validate()
        dossier.with_user(self.compliance).action_approve()
        return dossier

    def _signed_subscription(self, dossier):
        sub = self.env["logiflow.subscription"].with_user(self.commercial).create({
            "dossier_id": dossier.id, "plan_id": self.plan.id})
        sub.action_confirm()
        return sub

    @contextmanager
    def _spring_down(self):
        self.spring.down = True
        try:
            yield
        finally:
            self.spring.down = False

    # ------------------------------------------------------------------ conformité

    def test_dossier_starts_draft_with_one_line_per_required_document(self):
        dossier = self.env["logiflow.carrier.dossier"].with_user(self.commercial).create({"name": "Sahara Trans"})
        self.assertEqual(dossier.state, "draft")
        self.assertTrue(dossier.reference.startswith("TRP/"))
        self.assertEqual(sorted(dossier.document_ids.mapped("doc_type")), sorted(REQUIRED_TYPES))
        with self.assertRaises(UserError):
            dossier.action_submit()  # aucune pièce jointe

    def test_review_refuse_send_back_then_approve(self):
        dossier = self._dossier()
        dossier.action_submit()
        self.assertEqual(dossier.state, "under_review")

        rib = dossier.document_ids.filtered(lambda d: d.doc_type == "rib")
        with self.assertRaises(UserError):
            rib.with_user(self.commercial).action_validate()  # seul la conformité valide
        rib.with_user(self.compliance)._apply_review("refused", "RIB illisible")
        self.assertEqual(rib.state, "refused")
        with self.assertRaises(UserError):
            dossier.with_user(self.compliance).action_approve()  # une pièce n'est pas validée

        dossier.with_user(self.compliance)._do_send_back("RIB illisible")
        self.assertEqual(dossier.state, "draft")
        self.assertEqual(dossier.review_note, "RIB illisible")

        dossier.action_submit()
        self.assertEqual(rib.state, "pending")
        dossier.document_ids.with_user(self.compliance).action_validate()
        dossier.with_user(self.compliance).action_approve()
        self.assertEqual(dossier.state, "approved")
        self.assertEqual(dossier.approved_by_id, self.compliance)

    def test_relaxed_mode_allows_validation_and_approval_without_files(self):
        """Réglages désactivés (développement) : ni fichier ni 7 pièces exigés ; une pièce refusée bloque."""
        params = self.env["ir.config_parameter"].sudo()
        params.set_param("logiflow.documents_file_required", False)
        params.set_param("logiflow.documents_required_for_approval", False)
        dossier = self.env["logiflow.carrier.dossier"].with_user(self.commercial).create({
            "name": "Rif Cargo", "admin_email": "admin@rif.test"})
        dossier.action_submit()  # aucune pièce jointe : accepté
        self.assertEqual(dossier.state, "under_review")

        rib = dossier.document_ids.filtered(lambda d: d.doc_type == "rib")
        rib.with_user(self.compliance).action_validate()  # sans fichier
        self.assertEqual(rib.state, "validated")

        licence = dossier.document_ids.filtered(lambda d: d.doc_type != "rib")[:1]
        licence.with_user(self.compliance)._apply_review("refused", "Illisible")
        with self.assertRaises(UserError):
            dossier.with_user(self.compliance).action_approve()  # pièce refusée : toujours bloquant
        licence.with_user(self.compliance).action_validate()
        dossier.with_user(self.compliance).action_approve()  # 5 pièces encore en attente : accepté
        self.assertEqual(dossier.state, "approved")

    def test_insurance_needs_expiry_date_to_be_validated(self):
        dossier = self._dossier()
        insurance = dossier.document_ids.filtered(lambda d: d.doc_type == "insurance_goods")
        insurance.expiry_date = False
        with self.assertRaises(UserError):
            insurance.with_user(self.compliance).action_validate()

    def test_rg_lfa_03_commercial_owner_cannot_approve_own_dossier(self):
        dual = new_test_user(self.env, "dual.lf", groups="logiflow_saas_manager.group_logiflow_admin")
        dossier = self._dossier()
        dossier.user_id = dual
        dossier.action_submit()
        dossier.document_ids.with_user(self.compliance).action_validate()
        with self.assertRaises(UserError):
            dossier.with_user(dual).action_approve()
        dossier.with_user(self.compliance).action_approve()
        self.assertEqual(dossier.state, "approved")

    def test_direct_state_jump_is_refused(self):
        dossier = self._dossier()
        with self.assertRaises(UserError):
            dossier.state = "active"

    # ------------------------------------------------------------------ provisioning (US-LFA-06, US-SYS-01)

    def test_activate_requires_running_subscription_and_admin_role(self):
        dossier = self._approved_dossier()
        with self.assertRaises(UserError):
            dossier.with_user(self.admin).action_activate()
        self._signed_subscription(dossier)
        with self.assertRaises(UserError):
            dossier.with_user(self.commercial).action_activate()

    def test_activate_provisions_tenant_then_publishes_entitlements(self):
        dossier = self._approved_dossier()
        sub = self._signed_subscription(dossier)
        # Abonnement signé avant le tenant : les droits attendent dans la file.
        self.assertEqual(sub.entitlement_version, 1)
        self.assertEqual(sub.sync_state, "pending")
        self.assertFalse(self.spring.calls)

        dossier.with_user(self.admin).action_activate()

        self.assertEqual(dossier.state, "active")
        self.assertTrue(dossier.tenant_id)
        method, path, body, headers = self.spring.calls[0]
        self.assertEqual((method, path), ("POST", "/internal/tenants"))
        self.assertEqual(body["provisioningKey"], dossier.provisioning_key)
        self.assertEqual(body["odooRef"], dossier.reference)
        self.assertEqual(body["adminEmail"], "admin@atlas.test")
        self.assertEqual(headers["X-Internal-Api-Key"], "cle-de-test-0123456789-abcdefghij")
        self.assertTrue(headers["X-Correlation-Id"])
        # Les droits partent juste après le provisioning.
        put = [c for c in self.spring.calls if c[0] == "PUT"]
        self.assertEqual(len(put), 1)
        payload = put[0][2]
        self.assertEqual(payload["entitlementVersion"], 1)
        self.assertEqual(payload["planCode"], "PRO")
        self.assertEqual(payload["status"], "TRIAL")  # le plan Pro a 14 jours d'essai
        self.assertEqual(payload["quotas"]["vehicles"], 30)
        self.assertTrue(payload["features"]["api_access"])
        self.assertFalse(payload["features"]["international"])
        self.assertTrue(payload["validFrom"].endswith("T00:00:00Z"))
        self.assertEqual(sub.sync_state, "synced")

    def test_technical_failure_keeps_provisioning_and_retry_uses_same_key(self):
        dossier = self._approved_dossier()
        self._signed_subscription(dossier)
        with self._spring_down():
            dossier.with_user(self.admin).action_activate()
        self.assertEqual(dossier.state, "provisioning")
        self.assertIn("injoignable", dossier.last_error)
        first_key = dossier.provisioning_key

        dossier.with_user(self.admin).action_activate()  # « Relancer »
        self.assertEqual(dossier.state, "active")
        self.assertFalse(dossier.last_error)
        keys = {body["provisioningKey"] for m, p, body, _h in self.spring.calls if p == "/internal/tenants"}
        self.assertEqual(keys, {first_key})
        self.assertEqual(len(self.spring.tenants_by_key), 1)

    # ------------------------------------------------------------------ droits (US-LFA-07, US-SYS-02)

    def test_subscription_change_increments_version_and_retries_on_failure(self):
        dossier = self._approved_dossier()
        sub = self._signed_subscription(dossier)
        dossier.with_user(self.admin).action_activate()

        with self._spring_down():
            sub.with_user(self.commercial).write({"plan_id": self.env.ref("logiflow_saas_manager.plan_enterprise").id})
        self.assertEqual(sub.entitlement_version, 2)
        self.assertEqual(sub.sync_state, "failed")
        job = dossier.sudo().integration_job_ids.filtered(lambda j: j.entitlement_version == 2)
        self.assertEqual((job.state, job.attempts), ("pending", 1))

        # La tâche planifiée relance quand l'échéance est passée.
        job.next_attempt_date = fields.Datetime.now() - timedelta(minutes=1)
        self.env["logiflow.integration.job"]._cron_process()
        self.assertEqual(job.state, "done")
        self.assertEqual(sub.sync_state, "synced")
        self.assertEqual(self.spring.entitlement_versions[dossier.tenant_id], 2)

    def test_job_is_dead_after_business_refusal(self):
        dossier = self._approved_dossier()
        sub = self._signed_subscription(dossier)
        dossier.with_user(self.admin).action_activate()
        with patch(CLIENT, return_value=FakeResponse(422, {"detail": "Quota inconnu"})):
            sub.with_user(self.commercial).action_publish_entitlements()
        job = dossier.integration_job_ids.sorted("id")[-1]
        self.assertEqual(job.state, "dead")
        self.assertIn("Quota inconnu", job.last_error)
        self.assertTrue(dossier.activity_ids)

    def test_only_one_running_subscription(self):
        dossier = self._approved_dossier()
        self._signed_subscription(dossier)
        with self.assertRaises(ValidationError):
            self._signed_subscription(dossier)

    # ------------------------------------------------------------------ suspension / clôture (US-LFA-08)

    def test_suspend_reactivate_close_are_synchronised(self):
        dossier = self._approved_dossier()
        sub = self._signed_subscription(dossier)
        dossier.with_user(self.admin).action_activate()
        tenant = dossier.tenant_id

        wizard_action = dossier.with_user(self.admin).action_suspend()
        wizard = self.env["logiflow.reason.wizard"].browse(wizard_action["res_id"])
        wizard.write({"suspension_reason": "UNPAID", "reason": "Facture de novembre impayée"})
        wizard.with_user(self.admin).action_confirm()
        self.assertEqual(dossier.state, "suspended")
        self.assertEqual(dossier.suspension_reason, "UNPAID")
        suspend_call = [c for c in self.spring.calls if c[1] == "/internal/tenants/%s/suspend" % tenant]
        self.assertEqual(suspend_call[0][2], {"reason": "UNPAID"})

        dossier.with_user(self.admin).action_reactivate()
        self.assertEqual(dossier.state, "active")
        self.assertIn("/internal/tenants/%s/activate" % tenant, self.spring.paths("POST"))

        dossier.with_user(self.admin).action_close()
        self.assertEqual(dossier.state, "closed")
        self.assertEqual(sub.state, "cancelled")
        self.assertIn("/internal/tenants/%s/close" % tenant, self.spring.paths("POST"))
        last_put = [c for c in self.spring.calls if c[0] == "PUT"][-1]
        self.assertEqual(last_put[2]["status"], "CANCELLED")

    def test_calls_of_a_dossier_are_sent_in_order(self):
        dossier = self._approved_dossier()
        self._signed_subscription(dossier)
        dossier.with_user(self.admin).action_activate()
        with self._spring_down():
            dossier.with_user(self.admin)._do_suspend("SANCTION")
            dossier.with_user(self.admin).action_reactivate()
        jobs = dossier.sudo().integration_job_ids.filtered(
            lambda j: j.job_type in ("suspend", "activate")).sorted("id")
        self.assertEqual(jobs.mapped("state"), ["pending", "pending"])
        self.assertEqual(jobs[1].attempts, 0)  # le second attend le premier
        jobs.write({"next_attempt_date": fields.Datetime.now() - timedelta(minutes=1)})
        self.env["logiflow.integration.job"]._cron_process()
        self.assertEqual(jobs.mapped("state"), ["done", "done"])
        tenant = dossier.tenant_id
        order = [p for p in self.spring.paths("POST") if p.startswith("/internal/tenants/%s/" % tenant)]
        self.assertEqual(order[-2:], ["/internal/tenants/%s/suspend" % tenant, "/internal/tenants/%s/activate" % tenant])

    # ------------------------------------------------------------------ consommation et expirations

    def test_usage_is_rendered(self):
        dossier = self._approved_dossier()
        self._signed_subscription(dossier)
        dossier.with_user(self.admin).action_activate()
        dossier.with_user(self.admin).action_refresh_usage()
        self.assertIn("30", dossier.usage_html)
        self.assertTrue(dossier.usage_date)

    def test_expired_critical_document_proposes_marketplace_block(self):
        dossier = self._approved_dossier()
        self._signed_subscription(dossier)
        dossier.with_user(self.admin).action_activate()
        insurance = dossier.document_ids.filtered(lambda d: d.doc_type == "insurance_liability")
        insurance.expiry_date = date.today() - timedelta(days=1)
        self.env["logiflow.compliance.document"]._cron_check_expirations()
        self.assertTrue(dossier.marketplace_block_proposed)
        self.assertTrue(dossier.activity_ids)

        dossier.with_user(self.compliance).action_block_marketplace()
        self.assertEqual(dossier.marketplace_status, "blocked")
        self.assertIn("/internal/carriers/%s/block" % dossier.tenant_id, self.spring.paths("POST"))

    def test_publish_on_marketplace_calls_spring(self):
        dossier = self._approved_dossier()
        self._signed_subscription(dossier)
        dossier.with_user(self.admin).action_activate()
        dossier.with_user(self.compliance).action_publish_marketplace()
        self.assertEqual(dossier.marketplace_status, "published")
        self.assertIn("/internal/carriers/%s/publish" % dossier.tenant_id, self.spring.paths("POST"))

    def test_refused_publication_reverts_to_not_published(self):
        dossier = self._approved_dossier()
        self._signed_subscription(dossier)
        dossier.with_user(self.admin).action_activate()
        self.spring.refuse_publish = True
        dossier.with_user(self.compliance).action_publish_marketplace()
        # LogiSphere refuse (profil HIDDEN) : Odoo ne prétend pas que le transporteur est publié.
        self.assertEqual(dossier.marketplace_status, "none")
        self.assertIn("409", dossier.last_error or "")

    def test_crm_opportunity_creates_draft_dossier(self):
        lead = self.env["crm.lead"].with_user(self.commercial).create({
            "name": "Atlas – flotte 20 camions", "type": "opportunity",
            "partner_name": "Atlas Logistique", "email_from": "dg@atlas.test"})
        action = lead.action_create_logiflow_dossier()
        dossier = self.env["logiflow.carrier.dossier"].browse(action["res_id"])
        self.assertEqual(dossier.state, "draft")
        self.assertEqual(dossier.lead_id, lead)
        self.assertEqual(dossier.admin_email, "dg@atlas.test")
        self.assertEqual(lead.action_create_logiflow_dossier()["res_id"], dossier.id)

    # ------------------------------------------------------------------ inscriptions faites sur le site

    def _register_on_site(self, name="Rif Express"):
        tenant = str(uuid.uuid4())
        self.spring.pending.append({"id": tenant, "name": name, "status": "UNDER_REVIEW",
                                    "submittedAt": "2026-12-16T09:30:00.123456Z"})
        return tenant

    def test_site_registration_is_imported_once(self):
        tenant = self._register_on_site()
        Dossier = self.env["logiflow.carrier.dossier"].with_user(self.compliance)
        Dossier.action_sync_registrations()
        # Le bouton d'en-tête de liste appelle la méthode avec les identifiants sélectionnés (ici aucun).
        from odoo.service.model import call_kw
        call_kw(Dossier, "action_sync_registrations", [[]], {})  # rejouer ne crée pas de doublon
        dossier = Dossier.search([("tenant_id", "=", tenant)])
        self.assertEqual(len(dossier), 1)
        self.assertEqual((dossier.state, dossier.origin, dossier.name),
                         ("under_review", "self_registration", "Rif Express"))
        self.assertEqual(str(dossier.submitted_date), "2026-12-16 09:30:00")
        self.assertEqual(sorted(dossier.document_ids.mapped("doc_type")), sorted(REQUIRED_TYPES))

    def test_site_registration_rejected_then_resubmitted_then_activated(self):
        tenant = self._register_on_site()
        self.env["logiflow.carrier.dossier"]._cron_sync_registrations()
        dossier = self.env["logiflow.carrier.dossier"].search([("tenant_id", "=", tenant)])

        # Refus : le motif part vers Spring, le transporteur corrige dans l'application.
        dossier.with_user(self.compliance)._do_send_back("ICE manquant")
        self.assertEqual(dossier.state, "draft")
        self.assertEqual(self.spring.pending[0]["status"], "DRAFT")
        self.assertEqual(self.spring.calls[-1][2], {"reason": "ICE manquant"})
        with self.assertRaises(UserError):
            dossier.action_submit()  # c'est le transporteur qui resoumet

        # Resoumission dans l'application → le dossier revient en vérification à la synchronisation.
        self.spring.pending[0]["status"] = "UNDER_REVIEW"
        self.env["logiflow.carrier.dossier"]._cron_sync_registrations()
        self.assertEqual(dossier.state, "under_review")

        for doc in dossier.document_ids:
            doc.write({"file": PDF, "expiry_date": date.today() + timedelta(days=365)})
        dossier.document_ids.with_user(self.compliance).action_validate()
        dossier.with_user(self.compliance).action_approve()
        self._signed_subscription(dossier)
        dossier.with_user(self.admin).action_activate()

        # Le tenant existant est validé (approve), aucun nouveau tenant n'est créé.
        self.assertEqual(dossier.state, "active")
        self.assertEqual(dossier.tenant_id, tenant)
        self.assertNotIn("/internal/tenants", self.spring.paths("POST"))
        approve = [c for c in self.spring.calls if c[1] == "/internal/tenants/%s/approve" % tenant]
        self.assertEqual(approve[0][2], {"odooRef": dossier.reference})
        self.assertIn("/internal/tenants/%s/entitlements" % tenant, self.spring.paths("PUT"))

    def test_sync_reports_spring_unavailable(self):
        with self._spring_down():
            action = self.env["logiflow.carrier.dossier"].with_user(self.commercial).action_sync_registrations()
        self.assertEqual(action["params"]["type"], "danger")

    def test_api_key_can_come_from_environment(self):
        """La clé peut venir de LOGIFLOW_INTERNAL_API_KEY (erp/.env via docker-compose)."""
        import os
        self.env["ir.config_parameter"].sudo().set_param("logiflow.spring_api_key", False)
        with patch.dict(os.environ, {"LOGIFLOW_INTERNAL_API_KEY": "cle-depuis-env-0123456789-abcdefghijkl"}):
            self.env["logiflow.carrier.dossier"].with_user(self.commercial).action_sync_registrations()
        self.assertEqual(self.spring.calls[-1][3]["X-Internal-Api-Key"], "cle-depuis-env-0123456789-abcdefghijkl")
        with patch.dict(os.environ, {}, clear=True):
            action = self.env["logiflow.carrier.dossier"].with_user(self.commercial).action_sync_registrations()
        self.assertIn("LOGIFLOW_INTERNAL_API_KEY", action["params"]["message"])
