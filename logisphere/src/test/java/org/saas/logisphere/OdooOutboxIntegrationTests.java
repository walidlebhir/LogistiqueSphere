package org.saas.logisphere;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.carrier.dto.RegisterCarrier;
import org.saas.logisphere.carrier.service.CarrierService;
import org.saas.logisphere.odoointegration.infrastructure.entity.OutboxEvent;
import org.saas.logisphere.odoointegration.infrastructure.entity.OutboxStatus;
import org.saas.logisphere.odoointegration.infrastructure.repository.OutboxEventRepository;
import org.saas.logisphere.odoointegration.service.OdooIntegrationService;
import org.saas.logisphere.payment.dto.PaymentCaptured;
import org.saas.logisphere.payment.dto.RefundCompleted;
import org.saas.logisphere.tenant.service.TenantService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Spring Boot → Odoo sur un vrai PostgreSQL (spéc. 15, RG-TR-41/44, skill outbox-inbox) avec un faux Odoo HTTP :
 * outbox écrite dans la même transaction (rollback ⇒ aucune ligne), relais, ordre par agrégat, DEAD puis relance
 * manuelle, ticket de support relié au numéro Odoo, statut de ticket versionné, demande de changement de formule.
 * Ignoré si Docker n'est pas disponible.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "logisphere.security.jwt-secret=test-only-jwt-secret-0123456789-abcdefghijklmnop",
        "logisphere.security.internal-api-key=" + OdooOutboxIntegrationTests.KEY,
        "logisphere.jobs.enabled=false"})
class OdooOutboxIntegrationTests {

    static final String KEY = "test-only-internal-key-0123456789-abcdefghij";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:17-3.5").asCompatibleSubstituteFor("postgres"));

    /** Faux Odoo : enregistre les événements reçus ; types refusés (422) ou en panne (503) configurables. */
    static final HttpServer ODOO;
    static final List<JsonNode> RECEIVED = new CopyOnWriteArrayList<>();
    static final Map<String, Integer> FAILING = new ConcurrentHashMap<>();
    static final Map<String, String> LAST_HEADERS = new ConcurrentHashMap<>();
    static final AtomicInteger TICKETS = new AtomicInteger();

    static {
        try {
            ODOO = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        ODOO.createContext("/logiflow/api/v1/events", exchange -> {
            JsonNode envelope = JSON.readTree(exchange.getRequestBody().readAllBytes());
            exchange.getRequestHeaders().forEach((k, v) -> LAST_HEADERS.put(k.toLowerCase(), v.getFirst()));
            String type = envelope.get("eventType").asString();
            int code = KEY.equals(exchange.getRequestHeaders().getFirst("X-LogiFlow-Api-Key"))
                    ? FAILING.getOrDefault(type, 200) : 401;
            String body;
            if (code == 200) {
                RECEIVED.add(envelope);
                body = "SupportTicketRequested".equals(type)
                        ? "{\"status\":\"processed\",\"result\":{\"odooTicketId\":\"HD-" + TICKETS.incrementAndGet() + "-" + UUID.randomUUID().toString().substring(0, 8) + "\"}}"
                        : "{\"status\":\"processed\",\"result\":{}}";
            } else {
                body = "{\"error\":{\"code\":\"REFUSED\",\"message\":\"refus de test " + code + "\"}}";
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(code, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        ODOO.start();
    }

    @DynamicPropertySource
    static void odoo(DynamicPropertyRegistry registry) {
        registry.add("logisphere.odoo.base-url", () -> "http://127.0.0.1:" + ODOO.getAddress().getPort());
    }

    @AfterAll
    static void stopOdoo() {
        ODOO.stop(0);
    }

    @Autowired MockMvc mvc;
    @Autowired CarrierService carriers;
    @Autowired TenantService tenants;
    @Autowired OutboxEventRepository outbox;
    @Autowired OdooIntegrationService integration;
    @Autowired ApplicationEventPublisher events;
    @Autowired PlatformTransactionManager transactionManager;

    @BeforeEach
    void reset() {
        FAILING.clear();
        // Vide la file entre les tests : seuls les événements du test courant sont envoyés.
        integration.relayDue();
        RECEIVED.clear();
    }

    @Test
    @DisplayName("RG-TR-41 : inscription → ligne PENDING dans la même transaction, envoyée avec corrélation et clé")
    void registrationIsWrittenThenRelayed() throws Exception {
        UUID[] carrier = registerCarrier("Atlas Fret");
        UUID tenantId = carrier[0];

        List<OutboxEvent> rows = rowsFor(tenantId);
        assertThat(rows).extracting(OutboxEvent::getEventType).containsExactly("TenantRegistered");
        assertThat(rows.getFirst().getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(rows.getFirst().getCorrelationId()).isNotBlank();

        assertThat(integration.relayDue().sent()).isGreaterThanOrEqualTo(1);

        JsonNode sent = received("TenantRegistered", tenantId);
        assertThat(sent.get("eventVersion").asInt()).isEqualTo(1);
        assertThat(sent.get("payload").get("name").asString()).isEqualTo("Atlas Fret SARL");
        assertThat(sent.get("payload").get("status").asString()).isEqualTo("UNDER_REVIEW");
        assertThat(LAST_HEADERS).containsKey("idempotency-key").containsKey("x-correlation-id");
        assertThat(outbox.findById(rows.getFirst().getId()).orElseThrow().getStatus()).isEqualTo(OutboxStatus.SENT);
    }

    @Test
    @DisplayName("Skill outbox-inbox : rollback métier ⇒ aucune ligne d'outbox")
    void rollbackWritesNothing() {
        UUID paymentId = UUID.randomUUID();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            events.publishEvent(new PaymentCaptured(paymentId, UUID.randomUUID(), new BigDecimal("120.00"), "MAD", Instant.now()));
            status.setRollbackOnly();
        });
        assertThat(rowsFor(paymentId)).isEmpty();
    }

    @Test
    @DisplayName("Ordre par agrégat : le remboursement attend la capture ; 422 → DEAD, relance manuelle → envoyé")
    void orderingDeadAndManualRetry() throws Exception {
        UUID paymentId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        inTransaction(() -> events.publishEvent(new PaymentCaptured(paymentId, bookingId, new BigDecimal("120.00"), "MAD", Instant.now())));
        inTransaction(() -> events.publishEvent(new RefundCompleted(UUID.randomUUID(), paymentId, bookingId, new BigDecimal("20.00"), "MAD", Instant.now())));

        // Odoo en panne pour les captures : le remboursement (même paiement) ne doit pas partir avant.
        FAILING.put("PaymentCaptured", 503);
        integration.relayDue();
        assertThat(statusesFor(paymentId)).containsExactly(OutboxStatus.FAILED, OutboxStatus.PENDING);
        assertThat(RECEIVED).noneMatch(e -> e.get("eventType").asString().equals("RefundCompleted"));

        // Refus définitif après relance : DEAD (alerte), visible dans la supervision.
        FAILING.put("PaymentCaptured", 422);
        OutboxEvent capture = rowsFor(paymentId).getFirst();
        mvc.perform(internal(post("/internal/odoo/outbox/{id}/retry", capture.getId()))).andExpect(status().isOk());
        integration.relayDue();
        assertThat(outbox.findById(capture.getId()).orElseThrow().getStatus()).isEqualTo(OutboxStatus.DEAD);
        mvc.perform(internal(get("/internal/odoo/outbox").param("status", "DEAD")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + capture.getId() + "')].lastError").value(org.hamcrest.Matchers.hasItem(
                        org.hamcrest.Matchers.containsString("refus de test 422"))));
        // Un DEAD ne bloque plus l'agrégat : le remboursement part.
        integration.relayDue();
        received("RefundCompleted", paymentId);

        // Correction côté Odoo puis relance manuelle : la capture part à son tour.
        FAILING.clear();
        mvc.perform(internal(post("/internal/odoo/outbox/{id}/retry", capture.getId())))
                .andExpect(jsonPath("$.status").value("PENDING"));
        integration.relayDue();
        assertThat(statusesFor(paymentId)).containsOnly(OutboxStatus.SENT);
        mvc.perform(internal(post("/internal/odoo/outbox/{id}/retry", capture.getId()))).andExpect(status().isConflict());
        mvc.perform(internal(post("/internal/odoo/outbox/{id}/retry", UUID.randomUUID()))).andExpect(status().isNotFound());
        mvc.perform(internal(get("/internal/odoo/outbox").param("status", "PERDU"))).andExpect(status().isUnprocessableEntity());
    }

    @Test
    @DisplayName("Spéc. 15 §3 : ticket ouvert → envoyé à Odoo → numéro Odoo relié ; statut Odoo versionné")
    void supportTicketRoundTrip() throws Exception {
        UUID[] carrier = registerCarrier("Sahara Log");
        tenants.approve(carrier[0], "ODOO-" + UUID.randomUUID());
        UUID user = carrier[1];

        JsonNode ticket = JSON.readTree(mvc.perform(as(user, post("/api/v1/support-tickets")).content("""
                        {"category":"DELAY","subject":"Livraison en retard","description":"Colis attendu hier",
                         "tenantId":"%s"}""".formatted(carrier[0])))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.synced").value(false))
                .andReturn().getResponse().getContentAsString());
        String ticketId = ticket.get("id").asString();

        integration.relayDue();
        JsonNode sent = received("SupportTicketRequested", UUID.fromString(ticketId));
        assertThat(sent.get("payload").get("description").asString()).isEqualTo("Colis attendu hier");

        String odooId = JSON.readTree(mvc.perform(as(user, get("/api/v1/support-tickets/{id}", ticketId)))
                        .andExpect(jsonPath("$.synced").value(true))
                        .andReturn().getResponse().getContentAsString())
                .get("odooTicketId").asString();
        assertThat(odooId).startsWith("HD-");

        // Statut envoyé par Odoo, puis un message plus ancien arrivé en retard : ignoré.
        mvc.perform(internal(put("/internal/support-tickets/{o}/status", odooId))
                        .content("{\"status\":\"IN_PROGRESS\",\"updatedAt\":\"2099-01-02T10:00:00Z\"}"))
                .andExpect(jsonPath("$.outcome").value("APPLIED"));
        mvc.perform(internal(put("/internal/support-tickets/{o}/status", odooId))
                        .content("{\"status\":\"OPEN\",\"updatedAt\":\"2099-01-01T10:00:00Z\"}"))
                .andExpect(jsonPath("$.outcome").value("STALE_IGNORED"))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        mvc.perform(internal(put("/internal/support-tickets/{o}/status", "HD-INCONNU"))
                        .content("{\"status\":\"OPEN\",\"updatedAt\":\"2099-01-01T10:00:00Z\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(put("/internal/support-tickets/{o}/status", odooId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"OPEN\",\"updatedAt\":\"2099-01-01T10:00:00Z\"}"))
                .andExpect(status().isUnauthorized());

        // Isolation : un autre utilisateur ne voit pas le ticket ; un tenant étranger est refusé (404).
        UUID[] other = registerCarrier("Rif Cargo");
        mvc.perform(as(other[1], get("/api/v1/support-tickets/{id}", ticketId))).andExpect(status().isNotFound());
        mvc.perform(as(other[1], post("/api/v1/support-tickets")).content("""
                        {"category":"OTHER","subject":"x","description":"y","tenantId":"%s"}""".formatted(carrier[0])))
                .andExpect(status().isNotFound());
        mvc.perform(as(user, post("/api/v1/support-tickets")).content("{\"category\":\"PANNE\",\"subject\":\"x\",\"description\":\"y\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("US-ADM-07 : demande de changement de formule → outbox (ADMIN, compte actif)")
    void planChangeRequest() throws Exception {
        UUID[] carrier = registerCarrier("Atlas Premium");
        UUID tenantId = carrier[0];

        // Compte encore en vérification : refusé.
        mvc.perform(as(carrier[1], post("/api/v1/tenants/{t}/subscription/change-requests", tenantId))
                        .content("{\"requestedPlanCode\":\"PRO\"}"))
                .andExpect(status().isConflict());

        tenants.approve(tenantId, "ODOO-" + UUID.randomUUID());
        mvc.perform(as(carrier[1], post("/api/v1/tenants/{t}/subscription/change-requests", tenantId))
                        .content("{\"requestedPlanCode\":\"pro\",\"comment\":\"Plus de véhicules\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.requestedPlanCode").value("PRO"))
                .andExpect(jsonPath("$.status").value("SENT_TO_ODOO"));

        // Même agrégat que l'inscription : 1er passage = TenantRegistered, 2e passage = la demande (ordre garanti).
        assertThat(integration.relayDue().sent()).isGreaterThanOrEqualTo(1);
        assertThat(RECEIVED).noneMatch(e -> e.get("eventType").asString().equals("PlanChangeRequested"));
        integration.relayDue();
        received("TenantRegistered", tenantId);
        JsonNode sent = received("PlanChangeRequested", tenantId);
        assertThat(sent.get("payload").get("comment").asString()).isEqualTo("Plus de véhicules");

        mvc.perform(as(UUID.randomUUID(), post("/api/v1/tenants/{t}/subscription/change-requests", tenantId))
                        .content("{\"requestedPlanCode\":\"PRO\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/tenants/{t}/subscription/change-requests", tenantId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"requestedPlanCode\":\"PRO\"}"))
                .andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------------------- Outils

    private UUID[] registerCarrier(String name) {
        String email = "admin-" + UUID.randomUUID() + "@example.test";
        var registration = carriers.register(new RegisterCarrier(email, "motdepasse42", "Admin", name, null, "fr",
                name + " SARL", name));
        return new UUID[]{registration.tenantId(), registration.userId()};
    }

    private void inTransaction(Runnable action) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> action.run());
    }

    private List<OutboxEvent> rowsFor(UUID aggregateId) {
        return outbox.findAll().stream()
                .filter(e -> e.getAggregateId().equals(aggregateId))
                .sorted(java.util.Comparator.comparing(OutboxEvent::getCreatedAt).thenComparing(OutboxEvent::getId))
                .toList();
    }

    private List<OutboxStatus> statusesFor(UUID aggregateId) {
        return rowsFor(aggregateId).stream().map(OutboxEvent::getStatus).toList();
    }

    private static JsonNode received(String type, UUID aggregateId) {
        return RECEIVED.stream()
                .filter(e -> e.get("eventType").asString().equals(type)
                        && e.get("aggregateId").asString().equals(aggregateId.toString()))
                .findFirst()
                .orElseThrow(() -> new AssertionError(type + " " + aggregateId + " non reçu par le faux Odoo"));
    }

    private static MockHttpServletRequestBuilder internal(MockHttpServletRequestBuilder request) {
        return request.header("X-Internal-Api-Key", KEY).contentType(MediaType.APPLICATION_JSON);
    }

    private static MockHttpServletRequestBuilder as(UUID userId, MockHttpServletRequestBuilder request) {
        return request.with(jwt().jwt(j -> j.subject(userId.toString()))).contentType(MediaType.APPLICATION_JSON);
    }
}
