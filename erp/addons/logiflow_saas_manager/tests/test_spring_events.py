# -*- coding: utf-8 -*-
"""Tests de la réception des événements Spring Boot → Odoo (spécification 15, RG-TR-40/41/44).

Vérifie l'inbox idempotente (même eventId → même résultat, aucun doublon), le refus définitif des contenus
invalides (422, aucun effet partiel), chaque traitement (inscription, resoumission, finance, ticket, demande de
formule), le renvoi du statut des tickets vers Spring Boot et la sécurité du point d'entrée HTTP.
"""
import json
import uuid
from unittest.mock import patch

from odoo.tests import HttpCase, TransactionCase, new_test_user, tagged

from .test_carrier_lifecycle import CLIENT, FakeResponse

KEY = "cle-de-test-0123456789-abcdefghij"


def envelope(event_type, payload, event_id=None, version=1):
    return {"eventId": event_id or str(uuid.uuid4()), "eventType": event_type, "eventVersion": version,
            "aggregateType": "TEST", "aggregateId": str(uuid.uuid4()), "occurredAt": "2026-12-16T10:00:00Z",
            "correlationId": "corr-test", "payload": payload}


class FakeSpringTickets:
    """Faux Spring Boot pour les statuts de tickets : mémorise les appels, peut répondre 404 ou être en panne."""

    def __init__(self):
        self.calls = []
        self.status = 200

    def __call__(self, method, url, headers=None, json=None, timeout=None):
        self.calls.append((method, url.split("8081", 1)[-1], json))
        if self.status != 200:
            return FakeResponse(self.status, {"detail": "erreur de test"})
        return FakeResponse(200, {"outcome": "APPLIED", "status": json["status"]})


@tagged("post_install", "-at_install", "logiflow")
class TestSpringEvents(TransactionCase):

    @classmethod
    def setUpClass(cls):
        super().setUpClass()
        params = cls.env["ir.config_parameter"].sudo()
        params.set_param("logiflow.spring_base_url", "http://spring.test:8081")
        params.set_param("logiflow.spring_api_key", KEY)
        cls.Inbox = cls.env["logiflow.inbox.event"].sudo()
        cls.agent = new_test_user(cls.env, "agent.support.lf",
                                  groups="logiflow_saas_manager.group_logiflow_commercial")

    def setUp(self):
        super().setUp()
        self.spring = FakeSpringTickets()
        patcher = patch(CLIENT, side_effect=self.spring)
        patcher.start()
        self.addCleanup(patcher.stop)

    def _registered(self, tenant_id=None, name="Atlas Fret SARL"):
        tenant_id = tenant_id or str(uuid.uuid4())
        status, body = self.Inbox._receive(envelope("TenantRegistered", {
            "tenantId": tenant_id, "name": name, "status": "UNDER_REVIEW",
            "submittedAt": "2026-12-16T09:59:00Z"}))
        self.assertEqual(status, 200, body)
        return tenant_id, self.env["logiflow.carrier.dossier"].browse(body["result"]["dossierId"])

    # ------------------------------------------------------------------ inbox

    def test_registration_creates_dossier_once_even_if_event_is_resent(self):
        env = envelope("TenantRegistered", {"tenantId": str(uuid.uuid4()), "name": "Rif Cargo SARL",
                                            "submittedAt": "2026-12-16T09:59:00Z"})
        first = self.Inbox._receive(env)
        replay = self.Inbox._receive(env)

        self.assertEqual(first[0], 200)
        self.assertEqual(first[1]["status"], "processed")
        self.assertEqual(replay[1]["status"], "duplicate")
        self.assertEqual(replay[1]["result"], first[1]["result"])
        dossier = self.env["logiflow.carrier.dossier"].browse(first[1]["result"]["dossierId"])
        self.assertEqual(dossier.state, "under_review")
        self.assertEqual(dossier.origin, "self_registration")
        self.assertEqual(self.env["logiflow.carrier.dossier"].search_count(
            [("tenant_id", "=", dossier.tenant_id)]), 1)
        event = self.Inbox.search([("event_id", "=", env["eventId"])])
        self.assertEqual((event.state, event.deliveries, event.correlation_id), ("done", 2, "corr-test"))

    def test_same_tenant_in_a_new_event_does_not_duplicate_the_dossier(self):
        tenant_id, dossier = self._registered()
        _tenant, again = self._registered(tenant_id)
        self.assertEqual(again, dossier)

    def test_resubmission_puts_a_draft_dossier_back_under_review(self):
        tenant_id, dossier = self._registered()
        dossier.write({"state": "draft"})
        status, body = self.Inbox._receive(envelope("TenantResubmitted", {
            "tenantId": tenant_id, "name": "Atlas Fret Corrigé", "previousStatus": "DRAFT"}))
        self.assertEqual(status, 200)
        self.assertEqual(body["result"]["outcome"], "resubmitted")
        self.assertEqual(dossier.state, "under_review")
        self.assertEqual(dossier.name, "Atlas Fret Corrigé")

    def test_invalid_envelopes_and_unknown_types_are_refused_with_422(self):
        self.assertEqual(self.Inbox._receive("pas un objet")[0], 422)
        self.assertEqual(self.Inbox._receive(dict(envelope("TenantRegistered", {}), eventId="id avec espaces"))[0], 422)
        self.assertEqual(self.Inbox._receive(envelope("TenantRegistered", {"tenantId": "t"}, version=2))[0], 422)
        status, body = self.Inbox._receive(envelope("InvoicePaid", {"x": 1}))
        self.assertEqual(status, 422)
        self.assertIn("inconnu", body["error"]["message"])

    def test_invalid_payload_leaves_no_partial_effect_then_can_be_reprocessed(self):
        env = envelope("SupportTicketRequested", {
            "ticketReferenceId": str(uuid.uuid4()), "category": "PANNE", "subject": "Retard",
            "description": "Colis attendu hier"})
        status, body = self.Inbox._receive(env)
        self.assertEqual(status, 422)
        self.assertIn("Catégorie", body["error"]["message"])
        event = self.Inbox.search([("event_id", "=", env["eventId"])])
        self.assertEqual(event.state, "error")
        self.assertFalse(self.env["logiflow.support.ticket"].search(
            [("spring_ticket_id", "=", env["payload"]["ticketReferenceId"])]))

        # Correction de la donnée côté Odoo (ici : le contenu enregistré) puis « Retraiter ».
        event.payload = dict(event.payload, category="DELAY")
        event.action_reprocess()
        self.assertEqual(event.state, "done")
        self.assertTrue(event.result["odooTicketId"].startswith("LF-TCK-"))

    def test_unexpected_error_returns_500_so_spring_retries(self):
        with patch.object(type(self.env["logiflow.finance.transaction"]), "_receive",
                          side_effect=RuntimeError("base verrouillée")):
            status, body = self.Inbox._receive(envelope("PaymentCaptured", {
                "paymentId": str(uuid.uuid4()), "amount": "10.00", "currency": "EUR"}))
        self.assertEqual(status, 500)
        self.assertEqual(body["error"]["code"], "PROCESSING_FAILED")

    # ------------------------------------------------------------------ finance

    def test_finance_events_are_journaled_once_and_linked_to_the_carrier(self):
        tenant_id, dossier = self._registered()
        commission_id = str(uuid.uuid4())
        env = envelope("CommissionCalculated", {
            "commissionId": commission_id, "bookingId": str(uuid.uuid4()), "tenantId": tenant_id,
            "commissionAmount": 18.5, "currency": "EUR", "occurredAt": "2026-12-16T10:00:00Z"})
        self.assertEqual(self.Inbox._receive(env)[0], 200)
        # Même commission dans un autre événement (ex. rejoué manuellement côté Spring) : pas de doublon.
        self.assertEqual(self.Inbox._receive(dict(env, eventId=str(uuid.uuid4())))[0], 200)

        transactions = self.env["logiflow.finance.transaction"].search([("external_id", "=", commission_id)])
        self.assertEqual(len(transactions), 1)
        self.assertEqual(transactions.transaction_type, "commission")
        self.assertEqual(transactions.dossier_id, dossier)
        self.assertAlmostEqual(transactions.amount, 18.5)

        payment = {"paymentId": str(uuid.uuid4()), "bookingId": str(uuid.uuid4()), "amount": "120.00",
                   "currency": "EUR"}
        self.assertEqual(self.Inbox._receive(envelope("PaymentCaptured", payment))[0], 200)
        self.assertEqual(self.Inbox._receive(envelope("RefundCompleted", dict(
            payment, refundId=str(uuid.uuid4()), amount="20.00")))[0], 200)

    def test_finance_event_with_bad_amount_or_currency_is_refused(self):
        bad_amount = {"paymentId": str(uuid.uuid4()), "amount": "-3", "currency": "EUR"}
        bad_currency = {"paymentId": str(uuid.uuid4()), "amount": "3", "currency": "XXZ"}
        self.assertEqual(self.Inbox._receive(envelope("PaymentCaptured", bad_amount))[0], 422)
        self.assertEqual(self.Inbox._receive(envelope("PaymentCaptured", bad_currency))[0], 422)

    # ------------------------------------------------------------------ support

    def test_ticket_is_created_and_its_status_is_sent_back_to_spring(self):
        tenant_id, dossier = self._registered()
        spring_id = str(uuid.uuid4())
        status, body = self.Inbox._receive(envelope("SupportTicketRequested", {
            "ticketReferenceId": spring_id, "openedByUserId": str(uuid.uuid4()), "tenantId": tenant_id,
            "category": "DAMAGED", "subject": "Colis abîmé", "description": "Carton enfoncé",
            "occurredAt": "2026-12-16T10:00:00Z"}))
        self.assertEqual(status, 200)
        ticket = self.env["logiflow.support.ticket"].search([("spring_ticket_id", "=", spring_id)])
        self.assertEqual(body["result"]["odooTicketId"], ticket.name)
        self.assertEqual(ticket.dossier_id, dossier)
        self.assertFalse(self.spring.calls, "la création ne renvoie rien à Spring Boot")

        ticket.with_user(self.agent).action_take()
        self.assertEqual(ticket.user_id, self.agent)
        method, path, payload = self.spring.calls[-1]
        self.assertEqual((method, path), ("PUT", "/internal/support-tickets/%s/status" % ticket.name))
        self.assertEqual(payload["status"], "IN_PROGRESS")
        self.assertTrue(payload["updatedAt"].endswith("Z"))
        self.assertEqual(ticket.integration_job_ids.state, "done")

    def test_ticket_status_sync_is_retried_when_spring_is_down_or_not_yet_linked(self):
        _status, body = self.Inbox._receive(envelope("SupportTicketRequested", {
            "ticketReferenceId": str(uuid.uuid4()), "category": "DELAY", "subject": "Retard",
            "description": "Toujours rien"}))
        ticket = self.env["logiflow.support.ticket"].search([("name", "=", body["result"]["odooTicketId"])])

        self.spring.status = 404
        ticket.action_resolve()
        job = ticket.integration_job_ids
        self.assertEqual((job.state, job.attempts), ("pending", 1))

        self.spring.status = 200
        job.action_retry()
        self.assertEqual(job.state, "done")
        self.assertEqual(self.spring.calls[-1][2]["status"], "RESOLVED")

    # ------------------------------------------------------------------ formule

    def test_plan_change_request_creates_a_task_for_the_sales_rep(self):
        tenant_id, dossier = self._registered()
        dossier.user_id = self.agent
        payload = {"requestId": str(uuid.uuid4()), "tenantId": tenant_id, "currentPlanCode": "STARTER",
                   "requestedPlanCode": "PRO", "comment": "Plus de véhicules"}
        status, body = self.Inbox._receive(envelope("PlanChangeRequested", payload))
        self.assertEqual(status, 200)
        request = self.env["logiflow.plan.change.request"].browse(body["result"]["planChangeRequestId"])
        self.assertEqual(request.requested_plan_id, self.env.ref("logiflow_saas_manager.plan_pro"))
        self.assertEqual(request.activity_ids.user_id, self.agent)
        self.assertEqual(request.state, "new")

        unknown = dict(payload, requestId=str(uuid.uuid4()), tenantId=str(uuid.uuid4()))
        self.assertEqual(self.Inbox._receive(envelope("PlanChangeRequested", unknown))[0], 422)


@tagged("post_install", "-at_install", "logiflow")
class TestSpringEventsEndpoint(HttpCase):
    """Point d'entrée HTTP : clé obligatoire (temps constant), JSON valide, Idempotency-Key cohérente."""

    URL = "/logiflow/api/v1/events"

    def setUp(self):
        super().setUp()
        self.env["ir.config_parameter"].sudo().set_param("logiflow.spring_api_key", KEY)

    def _post(self, body, key=KEY, idempotency=None):
        headers = {"Content-Type": "application/json", "X-Correlation-Id": "corr-http"}
        if key is not None:
            headers["X-LogiFlow-Api-Key"] = key
        if idempotency:
            headers["Idempotency-Key"] = idempotency
        data = body if isinstance(body, str) else json.dumps(body)
        return self.url_open(self.URL, data=data, headers=headers)

    def test_key_is_required(self):
        env = envelope("TenantRegistered", {"tenantId": str(uuid.uuid4()), "name": "X"})
        self.assertEqual(self._post(env, key=None).status_code, 401)
        self.assertEqual(self._post(env, key="mauvaise-cle").status_code, 401)

    def test_event_is_processed_then_acknowledged_as_duplicate(self):
        env = envelope("TenantRegistered", {"tenantId": str(uuid.uuid4()), "name": "Sahara Log"})
        first = self._post(env, idempotency=env["eventId"])
        self.assertEqual(first.status_code, 200, first.text)
        self.assertEqual(first.json()["status"], "processed")
        self.assertEqual(first.headers.get("X-Correlation-Id"), "corr-http")
        second = self._post(env, idempotency=env["eventId"])
        self.assertEqual(second.json()["status"], "duplicate")

    def test_bad_requests(self):
        env = envelope("TenantRegistered", {"tenantId": str(uuid.uuid4())})
        self.assertEqual(self._post("{pas du json").status_code, 400)
        self.assertEqual(self._post(env, idempotency="autre-cle").status_code, 400)
        self.assertEqual(self._post(envelope("Inconnu", {})).status_code, 422)
