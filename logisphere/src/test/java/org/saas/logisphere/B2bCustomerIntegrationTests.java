package org.saas.logisphere;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Parcours HTTP du client professionnel sur un vrai PostgreSQL (migration V33 comprise) : inscription séparée,
 * organisation, collaborateur MEMBER, carnet, import CSV idempotent, clé d'API et API publique, isolation entre
 * organisations (404) et droits OWNER / MEMBER (403). Ignoré si Docker n'est pas disponible.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "logisphere.security.jwt-secret=test-only-jwt-secret-0123456789-abcdefghijklmnop",
        "logisphere.security.internal-api-key=test-only-internal-key-0123456789-abcdefghij",
        "logisphere.jobs.enabled=false"})
class B2bCustomerIntegrationTests {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:17-3.5").asCompatibleSubstituteFor("postgres"));

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String ORG = "/api/v1/customers/me/organization";

    @Autowired MockMvc mvc;

    @Test
    @DisplayName("Parcours complet OWNER / MEMBER, import idempotent, API par clé")
    void businessCustomerJourney() throws Exception {
        UUID owner = registerBusiness("IMPORT_EXPORT_AGENT");

        mvc.perform(as(owner, get(ORG))).andExpect(status().isOk())
                .andExpect(jsonPath("$.businessType").value("IMPORT_EXPORT_AGENT"))
                .andExpect(jsonPath("$.billingAddress.city").value("Casablanca"));

        // Collaborateur invité : MEMBER, sans droit de gestion.
        JsonNode invited = body(mvc.perform(as(owner, post(ORG + "/members")
                        .content("{\"email\":\"membre-" + UUID.randomUUID() + "@example.test\"}")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        UUID memberUser = UUID.fromString(invited.get("userId").asString());
        mvc.perform(as(memberUser, get(ORG + "/api-keys"))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("OWNER_REQUIRED"));

        // Carnet : ajout puis doublon refusé.
        String recipient = """
                {"contactName":"Amina El Fassi","contactPhone":"+212 661 23 45 67","line1":"12 bd Zerktouni",
                 "city":"Casablanca","postalCode":"20000","countryCode":"MA"}""";
        mvc.perform(as(memberUser, post(ORG + "/recipients").content(recipient))).andExpect(status().isCreated());
        mvc.perform(as(owner, post(ORG + "/recipients").content(recipient.replace("+212 661 23 45 67",
                "0661234567")))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_RECIPIENT"));

        // Import CSV : 1 créée, 1 erreur ; réimport → doublon, rien de créé (CA5).
        String csv = "reference_commande;destinataire;telephone;adresse;ville;poids_kg;contenu;montant_cod\\n"
                + "CMD-1;Amina;0661234567;12 bd Zerktouni;Casablanca;2,5;Vêtements;450\\n"
                + "CMD-2;Karim;0661234568;3 rue;Rabat;abc;Livres;\\n";
        String importBody = "{\"fileName\":\"lot.csv\",\"carrierStrategy\":\"CHEAPEST\",\"content\":\"" + csv + "\"}";
        mvc.perform(as(memberUser, post(ORG + "/shipment-imports").content(importBody)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.createdRows").value(1))
                .andExpect(jsonPath("$.errorRows").value(1))
                .andExpect(jsonPath("$.status").value("PARTIALLY_VALIDATED"));
        mvc.perform(as(owner, post(ORG + "/shipment-imports").content(importBody)))
                .andExpect(jsonPath("$.createdRows").value(0))
                .andExpect(jsonPath("$.duplicateRows").value(1));
        mvc.perform(as(owner, get(ORG + "/shipment-requests"))).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(as(owner, get(ORG + "/dashboard"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRequests").value(1))
                .andExpect(jsonPath("$.codToCollect[0].currency").value("MAD"));

        // Clé d'API : affichée une fois, utilisable, puis révoquée → 401 immédiat.
        JsonNode key = body(mvc.perform(as(owner, post(ORG + "/api-keys")
                        .content("{\"name\":\"ERP\",\"scopes\":[\"bookings:write\",\"tracking:read\"]}")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String secret = key.get("secret").asString();
        String keyId = key.get("key").get("id").asString();

        mvc.perform(get("/api/v1/integration/me")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_API_KEY"));
        mvc.perform(get("/api/v1/integration/me").header("X-Api-Key", secret)).andExpect(status().isOk());

        String apiBody = """
                {"orderReference":"WEB-1","recipientName":"Salma","recipientPhone":"0600000003",
                 "addressLine1":"Av. Hassan II","city":"Tanger","countryCode":"MA","weightKg":1.2,
                 "contents":"Chaussures"}""";
        mvc.perform(post("/api/v1/integration/shipment-requests").header("X-Api-Key", secret)
                        .header("Idempotency-Key", "idem-1").contentType(MediaType.APPLICATION_JSON).content(apiBody))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/integration/shipment-requests").header("X-Api-Key", secret)
                        .header("Idempotency-Key", "idem-1").contentType(MediaType.APPLICATION_JSON).content(apiBody))
                .andExpect(status().isOk()); // rejeu : même demande, aucun doublon

        mvc.perform(as(owner, post(ORG + "/api-keys/" + keyId + "/revoke"))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/integration/me").header("X-Api-Key", secret)).andExpect(status().isUnauthorized());

        // Membre retiré : accès coupé immédiatement.
        mvc.perform(as(owner, delete(ORG + "/members/" + invited.get("customerId").asString())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.membershipStatus").value("REMOVED"));
        mvc.perform(as(memberUser, get(ORG + "/shipment-requests"))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MEMBERSHIP_REVOKED"));
    }

    @Test
    @DisplayName("RG-TR-12 : une ressource d'une autre organisation est introuvable (404)")
    void organizationsAreIsolated() throws Exception {
        UUID ownerA = registerBusiness("ECOMMERCE");
        UUID ownerB = registerBusiness("COMPANY");
        JsonNode recipient = body(mvc.perform(as(ownerA, post(ORG + "/recipients").content("""
                        {"contactName":"Client A","contactPhone":"0600000001","line1":"Rue A","city":"Fès",
                         "countryCode":"MA"}"""))).andReturn().getResponse().getContentAsString());
        mvc.perform(as(ownerB, delete(ORG + "/recipients/" + recipient.get("id").asString())))
                .andExpect(status().isNotFound());
        mvc.perform(as(ownerB, get(ORG + "/recipients"))).andExpect(jsonPath("$.totalElements").value(0));
    }

    private UUID registerBusiness(String businessType) throws Exception {
        String email = "pro-" + UUID.randomUUID() + "@example.test";
        String request = """
                {"owner":{"email":"%s","password":"motdepasse42","firstName":"Nadia","lastName":"Pro","locale":"fr"},
                 "legalName":"Atlas Trading SARL","taxId":"001234567000089","billingEmail":"compta@atlas.test",
                 "billingAddress":{"line1":"45 bd Zerktouni","city":"Casablanca","countryCode":"MA"},
                 "marketingConsent":false,"businessType":"%s"}""".formatted(email, businessType);
        JsonNode profile = body(mvc.perform(post("/api/v1/customers/register/business")
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.organizationRole").value("OWNER"))
                .andReturn().getResponse().getContentAsString());
        assertThat(profile.get("type").asString()).isEqualTo("BUSINESS");
        return UUID.fromString(profile.get("userId").asString());
    }

    private static JsonNode body(String json) {
        return JSON.readTree(json);
    }

    private static MockHttpServletRequestBuilder as(UUID userId, MockHttpServletRequestBuilder request) {
        return request.with(jwt().jwt(j -> j.subject(userId.toString()))).contentType(MediaType.APPLICATION_JSON);
    }
}
