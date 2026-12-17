package org.saas.logisphere.odoointegration.infrastructure.client;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.odoointegration.config.OdooProperties;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Client Odoo contre un faux serveur HTTP local (jamais le vrai Odoo) : en-têtes, accusé, classement des erreurs
 * (transitoire / définitive), délai dépassé, Odoo arrêté, réponse non JSON.
 */
class OdooClientTest {

    private static final String KEY = "test-key-0123456789";
    private HttpServer server;
    private final AtomicReference<Integer> status = new AtomicReference<>(200);
    private final AtomicReference<String> body = new AtomicReference<>("{\"status\":\"processed\",\"result\":{\"odooTicketId\":\"HD-7\"}}");
    private final AtomicReference<Duration> delay = new AtomicReference<>(Duration.ZERO);
    private final Map<String, String> headers = new ConcurrentHashMap<>();
    private final AtomicReference<String> received = new AtomicReference<>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/logiflow/api/v1/events", exchange -> {
            exchange.getRequestHeaders().forEach((k, v) -> headers.put(k.toLowerCase(), v.getFirst()));
            received.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                Thread.sleep(delay.get().toMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = body.get().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status.get(), bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private OdooClient client(String key) {
        return new OdooClient(new OdooProperties("http://127.0.0.1:" + server.getAddress().getPort() + "/", key,
                "logiflow", Duration.ofSeconds(1), Duration.ofMillis(500), true, 10, Duration.ofMinutes(1)));
    }

    private static OdooEnvelope envelope() {
        return new OdooEnvelope(UUID.randomUUID(), "SupportTicketRequested", 1, "SUPPORT_TICKET", UUID.randomUUID(),
                Instant.parse("2026-12-16T10:00:00Z"), "corr-42",
                JsonMapper.builder().build().readTree("{\"subject\":\"Colis abîmé\",\"amount\":12.50}"));
    }

    @Test
    @DisplayName("Envoi : clé, Idempotency-Key = eventId, corrélation, base Odoo ; accusé lu")
    void sendsHeadersAndReadsAck() {
        OdooEnvelope envelope = envelope();
        OdooAck ack = client(KEY).send(envelope);

        assertThat(ack.duplicate()).isFalse();
        assertThat(ack.text("odooTicketId")).isEqualTo("HD-7");
        assertThat(headers).containsEntry("x-logiflow-api-key", KEY)
                .containsEntry("idempotency-key", envelope.eventId().toString())
                .containsEntry("x-correlation-id", "corr-42")
                .containsEntry("x-odoo-database", "logiflow");
        assertThat(received.get()).contains("\"eventType\":\"SupportTicketRequested\"")
                .contains("\"occurredAt\":\"2026-12-16T10:00:00Z\"")
                .contains("\"subject\":\"Colis abîmé\"");
    }

    @Test
    @DisplayName("Doublon : Odoo renvoie le résultat déjà enregistré")
    void duplicateAck() {
        body.set("{\"status\":\"duplicate\",\"result\":{\"odooTicketId\":\"HD-7\"}}");
        OdooAck ack = client(KEY).send(envelope());
        assertThat(ack.duplicate()).isTrue();
        assertThat(ack.text("odooTicketId")).isEqualTo("HD-7");
    }

    @Test
    @DisplayName("422 : refus définitif (pas de réessai), le détail d'Odoo est conservé")
    void unprocessableIsFinal() {
        status.set(422);
        body.set("{\"error\":{\"code\":\"INVALID_PAYLOAD\",\"message\":\"subject manquant\"}}");
        assertThatThrownBy(() -> client(KEY).send(envelope()))
                .isInstanceOfSatisfying(OdooClientException.class, e -> {
                    assertThat(e.retryable()).isFalse();
                    assertThat(e.status()).isEqualTo(422);
                    assertThat(e.getMessage()).contains("subject manquant").doesNotContain(KEY);
                });
    }

    @Test
    @DisplayName("503, 429 et 401 : transitoires, réessayés avec backoff")
    void transientStatuses() {
        for (int code : new int[]{503, 429, 401}) {
            status.set(code);
            body.set("{\"error\":{\"code\":\"X\"}}");
            assertThatThrownBy(() -> client(KEY).send(envelope()))
                    .isInstanceOfSatisfying(OdooClientException.class, e -> {
                        assertThat(e.retryable()).as("statut %d", code).isTrue();
                        assertThat(e.status()).isEqualTo(code);
                    });
        }
    }

    @Test
    @DisplayName("Délai de lecture dépassé et Odoo arrêté : transitoires (RG-TR-43)")
    void timeoutAndConnectionRefused() throws IOException {
        delay.set(Duration.ofSeconds(2));
        assertThatThrownBy(() -> client(KEY).send(envelope()))
                .isInstanceOfSatisfying(OdooClientException.class, e -> assertThat(e.retryable()).isTrue());

        int freePort;
        try (ServerSocket socket = new ServerSocket(0)) {
            freePort = socket.getLocalPort();
        }
        OdooClient down = new OdooClient(new OdooProperties("http://127.0.0.1:" + freePort, KEY, null,
                Duration.ofMillis(300), Duration.ofMillis(300), true, 10, Duration.ofMinutes(1)));
        assertThatThrownBy(() -> down.send(envelope()))
                .isInstanceOfSatisfying(OdooClientException.class, e -> {
                    assertThat(e.retryable()).isTrue();
                    assertThat(e.getMessage()).startsWith("Odoo injoignable");
                });
    }

    @Test
    @DisplayName("Page HTML au lieu du JSON (mauvaise base) et clé absente : transitoires, message explicite")
    void misconfiguration() {
        body.set("<html>Sélection de la base</html>");
        assertThatThrownBy(() -> client(KEY).send(envelope()))
                .isInstanceOfSatisfying(OdooClientException.class, e -> {
                    assertThat(e.retryable()).isTrue();
                    assertThat(e.getMessage()).contains("mal configurée");
                });
        assertThatThrownBy(() -> client(" ").send(envelope()))
                .isInstanceOfSatisfying(OdooClientException.class, e -> assertThat(e.getMessage()).contains("ODOO_API_KEY"));
    }
}
