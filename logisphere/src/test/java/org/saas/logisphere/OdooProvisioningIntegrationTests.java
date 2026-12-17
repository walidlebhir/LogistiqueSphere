package org.saas.logisphere;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.carrier.infrastructure.repository.CarrierRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contrat Odoo → Spring Boot sur un vrai PostgreSQL (spéc. 12 US-LFA-06/07/08/11, spéc. 15 US-SYS-01/02) :
 * provisioning idempotent, droits versionnés, consommation, suspension / réactivation / clôture rejouables,
 * authentification par clé interne. Ignoré si Docker n'est pas disponible.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "logisphere.security.jwt-secret=test-only-jwt-secret-0123456789-abcdefghijklmnop",
        "logisphere.security.internal-api-key=" + OdooProvisioningIntegrationTests.KEY,
        "logisphere.jobs.enabled=false"})
class OdooProvisioningIntegrationTests {

    static final String KEY = "test-only-internal-key-0123456789-abcdefghij";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:17-3.5").asCompatibleSubstituteFor("postgres"));

    @Autowired MockMvc mvc;
    @Autowired CarrierRepository carriers;

    @Test
    @DisplayName("/internal/** sans clé ou avec une mauvaise clé → 401")
    void internalApiRequiresTheKey() throws Exception {
        mvc.perform(post("/internal/tenants").contentType(MediaType.APPLICATION_JSON).content(provisionBody("k", "R")))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/internal/tenants/pending").header("X-Internal-Api-Key", "mauvaise-cle"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("US-SYS-01 : rejouer la même provisioning_key renvoie 200 et le même tenant, sans doublon")
    void provisioningIsIdempotent() throws Exception {
        String key = "prov-" + UUID.randomUUID();
        String ref = "res.partner," + UUID.randomUUID().toString().substring(0, 8);

        JsonNode first = json(internal(post("/internal/tenants")).content(provisionBody(key, ref)), 200);
        JsonNode replay = json(internal(post("/internal/tenants")).content(provisionBody(key, ref)), 200);

        assertThat(first.get("status").asString()).isEqualTo("ACTIVE");
        assertThat(first.get("odooRef").asString()).isEqualTo(ref);
        assertThat(replay.get("id").asString()).isEqualTo(first.get("id").asString());
        // Le profil transporteur est créé de façon asynchrone (événement TenantProvisioned).
        UUID tenantId = UUID.fromString(first.get("id").asString());
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(carriers.findByTenantId(tenantId)).isPresent());

        // Une autre clé avec la même référence Odoo est un conflit, pas un second tenant.
        mvc.perform(internal(post("/internal/tenants")).content(provisionBody("autre-" + key, ref)))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("US-LFA-07 / US-SYS-02 : droits versionnés, version ancienne ignorée, consommation lisible")
    void entitlementsAreVersioned() throws Exception {
        String tenantId = provision();

        JsonNode applied = json(internal(put("/internal/tenants/{t}/entitlements", tenantId)).content(entitlements(5, 10)), 200);
        JsonNode replay = json(internal(put("/internal/tenants/{t}/entitlements", tenantId)).content(entitlements(5, 10)), 200);
        JsonNode stale = json(internal(put("/internal/tenants/{t}/entitlements", tenantId)).content(entitlements(4, 2)), 200);

        assertThat(applied.get("outcome").asString()).isEqualTo("APPLIED");
        assertThat(replay.get("outcome").asString()).isEqualTo("ALREADY_APPLIED");
        assertThat(stale.get("outcome").asString()).isEqualTo("STALE_IGNORED");
        assertThat(stale.get("currentVersion").asInt()).isEqualTo(5);

        mvc.perform(internal(get("/internal/tenants/{t}/usage", tenantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planCode").value("PRO"))
                .andExpect(jsonPath("$.entitlementVersion").value(5))
                .andExpect(jsonPath("$.quotas.length()").value(5))
                .andExpect(jsonPath("$.quotas[1].metric").value("VEHICLES"))
                .andExpect(jsonPath("$.quotas[1].limit").value(10));

        mvc.perform(internal(put("/internal/tenants/{t}/entitlements", UUID.randomUUID())).content(entitlements(1, 1)))
                .andExpect(status().isNotFound());
        mvc.perform(internal(put("/internal/tenants/{t}/entitlements", tenantId))
                        .content(entitlements(6, 1).replace("\"vehicles\"", "\"camions\"")))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    @DisplayName("US-LFA-08 : suspension avec motif, réactivation et clôture, toutes rejouables")
    void suspendActivateClose() throws Exception {
        String tenantId = provision();
        String body = "{\"reason\":\"UNPAID\"}";

        mvc.perform(internal(post("/internal/tenants/{t}/suspend", tenantId)).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"))
                .andExpect(jsonPath("$.suspensionReason").value("UNPAID"));
        mvc.perform(internal(post("/internal/tenants/{t}/suspend", tenantId)).content(body))
                .andExpect(status().isOk());
        mvc.perform(internal(post("/internal/tenants/{t}/suspend", tenantId)).content("{\"reason\":\"VACANCES\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(internal(post("/internal/tenants/{t}/activate", tenantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.suspensionReason").doesNotExist());
        mvc.perform(internal(post("/internal/tenants/{t}/activate", tenantId))).andExpect(status().isOk());

        mvc.perform(internal(post("/internal/tenants/{t}/close", tenantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));
        mvc.perform(internal(post("/internal/tenants/{t}/close", tenantId))).andExpect(status().isOk());
        mvc.perform(internal(post("/internal/tenants/{t}/activate", tenantId))).andExpect(status().isConflict());

        mvc.perform(internal(get("/internal/tenants/{t}", UUID.randomUUID()))).andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- Outils

    private String provision() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        return json(internal(post("/internal/tenants")).content(provisionBody("prov-" + suffix, "res.partner," + suffix)), 200)
                .get("id").asString();
    }

    private static MockHttpServletRequestBuilder internal(MockHttpServletRequestBuilder request) {
        return request.header("X-Internal-Api-Key", KEY).contentType(MediaType.APPLICATION_JSON);
    }

    private JsonNode json(MockHttpServletRequestBuilder request, int expectedStatus) throws Exception {
        var result = mvc.perform(request).andExpect(status().is(expectedStatus)).andReturn();
        return JSON.readTree(result.getResponse().getContentAsString());
    }

    private static String provisionBody(String key, String ref) {
        return """
                {"provisioningKey": "%s", "odooRef": "%s", "name": "Atlas Transport %s",
                 "adminEmail": "admin-%s@example.test", "adminLocale": "fr"}
                """.formatted(key, ref, key, UUID.randomUUID());
    }

    private static String entitlements(int version, int vehicles) {
        return """
                {"entitlementVersion": %d, "odooSubscriptionRef": "SUB/2026/0001", "planCode": "PRO",
                 "status": "ACTIVE", "features": {"international": false, "ai_assistant": true},
                 "quotas": {"users": 25, "vehicles": %d, "shipments_monthly": 2000},
                 "validFrom": "2026-12-01T00:00:00Z", "validTo": null, "graceUntil": null}
                """.formatted(version, vehicles);
    }
}
