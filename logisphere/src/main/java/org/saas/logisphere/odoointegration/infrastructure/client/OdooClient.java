package org.saas.logisphere.odoointegration.infrastructure.client;

import org.saas.logisphere.odoointegration.config.OdooProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * Client HTTP vers le module Odoo {@code logiflow_saas_manager} (RG-TR-37 : jamais d'accès direct à la base Odoo).
 * <p>
 * Un seul point d'entrée : {@code POST {baseUrl}/logiflow/api/v1/events} avec les en-têtes
 * {@code X-LogiFlow-Api-Key} (clé partagée), {@code Idempotency-Key} (= identifiant de l'événement),
 * {@code X-Correlation-Id} et, si configuré, {@code X-Odoo-Database}.
 * <p>
 * Classement des erreurs (utilisé par le relais de l'outbox) :
 * <ul>
 *   <li>réseau / délai dépassé, 5xx, 408, 409, 425, 429 → transitoire, réessayé avec backoff ;</li>
 *   <li>401/403/404 → transitoire aussi : configuration à corriger (clé, URL, module non installé), les
 *       événements partiront une fois corrigée au lieu d'être perdus ;</li>
 *   <li>400, 422 et autres 4xx → refus définitif du contenu : DEAD + alerte, relance manuelle après correction.</li>
 * </ul>
 * Appelé uniquement HORS transaction (par le relais). Les tests utilisent un double, jamais le vrai Odoo.
 */
@Component
public class OdooClient {

    static final String EVENTS_PATH = "/logiflow/api/v1/events";
    private static final Logger log = LoggerFactory.getLogger(OdooClient.class);
    private static final Set<Integer> RETRYABLE_4XX = Set.of(401, 403, 404, 408, 409, 425, 429);
    private static final int MAX_ERROR_BODY = 300;

    private final OdooProperties properties;
    private final RestClient http;
    private final JsonMapper json;

    public OdooClient(OdooProperties properties) {
        this.properties = properties;
        this.json = JsonMapper.builder().build();
        HttpClient jdk = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .version(HttpClient.Version.HTTP_1_1)
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(jdk);
        factory.setReadTimeout(properties.readTimeout());
        this.http = RestClient.builder().baseUrl(properties.baseUrl()).requestFactory(factory).build();
    }

    /**
     * Envoie un événement à Odoo et renvoie son accusé de réception.
     *
     * @throws OdooClientException avec {@code retryable} selon la nature de l'échec
     */
    public OdooAck send(OdooEnvelope envelope) {
        if (!properties.hasApiKey()) {
            throw new OdooClientException("Clé d'API Odoo absente (ODOO_API_KEY / INTERNAL_API_KEY)", 0, true, null);
        }
        byte[] body = json.writeValueAsBytes(envelope);
        try {
            String response = http.post()
                    .uri(EVENTS_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .headers(h -> {
                        h.set("X-LogiFlow-Api-Key", properties.apiKey());
                        h.set("Idempotency-Key", envelope.eventId().toString());
                        if (envelope.correlationId() != null) {
                            h.set("X-Correlation-Id", envelope.correlationId());
                        }
                        if (properties.database() != null) {
                            h.set("X-Odoo-Database", properties.database());
                        }
                    })
                    .body(body)
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, (request, resp) -> {
                        int status = resp.getStatusCode().value();
                        String detail = readErrorBody(resp.getBody().readAllBytes());
                        boolean retryable = status >= 500 || RETRYABLE_4XX.contains(status);
                        throw new OdooClientException("Odoo a répondu " + status + " : " + detail, status, retryable, null);
                    })
                    .body(String.class);
            return parseAck(response);
        } catch (OdooClientException e) {
            throw e;
        } catch (ResourceAccessException e) {
            // Connexion refusée, DNS, délai dépassé : Odoo indisponible, les opérations LogiFlow continuent (RG-TR-43).
            throw new OdooClientException("Odoo injoignable : " + rootMessage(e), 0, true, e);
        } catch (RestClientException e) {
            throw new OdooClientException("Échec de l'appel Odoo : " + rootMessage(e), 0, true, e);
        }
    }

    /** Réponse 2xx attendue : {@code {"status": "processed"|"duplicate", "result": {...}}}. */
    private OdooAck parseAck(String response) {
        if (response == null || response.isBlank()) {
            return new OdooAck(false, json.createObjectNode());
        }
        try {
            JsonNode root = json.readTree(response);
            if (!root.isObject()) {
                throw new OdooClientException("Réponse Odoo inattendue (JSON objet attendu)", 200, true, null);
            }
            JsonNode result = root.get("result");
            boolean duplicate = "duplicate".equals(root.path("status").asString(""));
            return new OdooAck(duplicate, result == null || result.isNull() ? json.createObjectNode() : result);
        } catch (JacksonException e) {
            // Page HTML (sélecteur de base, proxy…) au lieu du JSON : souvent une URL ou une base mal configurée.
            log.warn("Réponse Odoo illisible (URL ou base mal configurée ?) : {}", abbreviate(response));
            throw new OdooClientException("Réponse Odoo illisible (URL ou base Odoo mal configurée ?)", 200, true, e);
        }
    }

    private static String readErrorBody(byte[] bytes) {
        String text = new String(bytes, StandardCharsets.UTF_8).replaceAll("\\s+", " ").trim();
        return text.isEmpty() ? "(corps vide)" : abbreviate(text);
    }

    private static String abbreviate(String text) {
        return text.length() <= MAX_ERROR_BODY ? text : text.substring(0, MAX_ERROR_BODY) + "…";
    }

    private static String rootMessage(Throwable e) {
        Throwable root = e;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getMessage();
        return root.getClass().getSimpleName() + (message == null ? "" : " (" + abbreviate(message) + ")");
    }
}
