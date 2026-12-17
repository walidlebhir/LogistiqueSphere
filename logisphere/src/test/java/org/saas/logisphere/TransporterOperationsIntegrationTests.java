package org.saas.logisphere;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.carrier.dto.RegisterCarrier;
import org.saas.logisphere.carrier.service.CarrierService;
import org.saas.logisphere.subscription.infrastructure.entity.EntitlementStatus;
import org.saas.logisphere.subscription.infrastructure.entity.SubscriptionEntitlement;
import org.saas.logisphere.subscription.infrastructure.repository.SubscriptionEntitlementRepository;
import org.saas.logisphere.tenant.dto.EmployeeRole;
import org.saas.logisphere.tenant.dto.InviteEmployee;
import org.saas.logisphere.tenant.service.TenantService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Parcours HTTP complet de l'entreprise de transport sur un vrai PostgreSQL (Testcontainers) :
 * flotte → dossier chauffeur → mission → affectation → acceptation → service → exécution, plus les contrôles
 * de sécurité (401 / 403 / 404 entre tenants), de quota et de concurrence d'affectation.
 * Ignoré si Docker n'est pas disponible.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "logisphere.security.jwt-secret=test-only-jwt-secret-0123456789-abcdefghijklmnop",
        "logisphere.security.internal-api-key=test-only-internal-key-0123456789-abcdefghij",
        "logisphere.jobs.enabled=false"})
class TransporterOperationsIntegrationTests {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:17-3.5").asCompatibleSubstituteFor("postgres"));

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired MockMvc mvc;
    @Autowired CarrierService carriers;
    @Autowired TenantService tenants;
    @Autowired SubscriptionEntitlementRepository entitlements;

    /** Entreprise A : admin, dispatcher, chauffeur (fiche employé). */
    private UUID tenantA;
    private UUID adminA;
    private UUID dispatcherA;
    private UUID driverUserA;
    private UUID driverEmployeeA;
    /** Entreprise B : seulement un admin. */
    private UUID tenantB;
    private UUID adminB;

    private final LocalDate tomorrow = LocalDate.now().plusDays(1);

    @BeforeEach
    void twoActiveCarriers() {
        var a = registerActiveCarrier("Atlas Express");
        tenantA = a[0];
        adminA = a[1];
        dispatcherA = activeEmployee(tenantA, adminA, EmployeeRole.DISPATCHER);
        driverUserA = activeEmployee(tenantA, adminA, EmployeeRole.DRIVER);
        driverEmployeeA = tenants.requireMembership(tenantA, driverUserA).employeeId();
        var b = registerActiveCarrier("Sahara Trans");
        tenantB = b[0];
        adminB = b[1];
    }

    @Test
    @DisplayName("Parcours complet : véhicule, chauffeur, mission, affectation, acceptation, service, exécution")
    void fullOperationalFlow() throws Exception {
        String vehicleId = createVehicle(tenantA, adminA, "11111-A-1", "VAN");
        String driverId = createDriver(tenantA, adminA, driverEmployeeA, "B");
        String missionId = createMission(tenantA, dispatcherA, "DELIVERY", null, null);

        // Affectation : proposée, la mission reste PLANNED (RG-DSP-01).
        mvc.perform(as(dispatcherA, post("/api/v1/tenants/{t}/missions/{m}/assign", tenantA, missionId))
                        .content("{\"driverId\":\"" + driverId + "\",\"vehicleId\":\"" + vehicleId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PLANNED"))
                .andExpect(jsonPath("$.assignment.status").value("PROPOSED"))
                .andExpect(jsonPath("$.assignment.vehiclePlate").value("11111-A-1"));

        // Le chauffeur voit sa mission, l'accepte.
        mvc.perform(as(driverUserA, get("/api/v1/tenants/{t}/my-missions?from={d}", tenantA, tomorrow)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(missionId));
        mvc.perform(as(driverUserA, post("/api/v1/tenants/{t}/my-missions/{m}/accept", tenantA, missionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"));

        // Démarrer sans être en service est refusé.
        mvc.perform(as(driverUserA, post("/api/v1/tenants/{t}/my-missions/{m}/start", tenantA, missionId)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("DRIVER_OFF_DUTY"));

        // Début de service avec le véhicule : chauffeur AVAILABLE, véhicule IN_USE.
        mvc.perform(as(driverUserA, post("/api/v1/tenants/{t}/drivers/me/shift/start", tenantA))
                        .content("{\"vehicleId\":\"" + vehicleId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availability").value("AVAILABLE"));
        mvc.perform(as(adminA, get("/api/v1/tenants/{t}/vehicles/{v}", tenantA, vehicleId)))
                .andExpect(jsonPath("$.status").value("IN_USE"));

        mvc.perform(as(driverUserA, post("/api/v1/tenants/{t}/my-missions/{m}/start", tenantA, missionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        // Fin de service impossible pendant la mission.
        mvc.perform(as(driverUserA, post("/api/v1/tenants/{t}/drivers/me/shift/end", tenantA)))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(as(driverUserA, post("/api/v1/tenants/{t}/my-missions/{m}/complete", tenantA, missionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
        mvc.perform(as(driverUserA, post("/api/v1/tenants/{t}/drivers/me/shift/end", tenantA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availability").value("OFF_DUTY"));
        mvc.perform(as(adminA, get("/api/v1/tenants/{t}/vehicles/{v}", tenantA, vehicleId)))
                .andExpect(jsonPath("$.status").value("AVAILABLE"));

        // Tableau de bord et journal d'audit.
        mvc.perform(as(dispatcherA, get("/api/v1/tenants/{t}/operations/overview?date={d}", tenantA, tomorrow)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.missionsByStatus.COMPLETED").value(1))
                .andExpect(jsonPath("$.fleet.total").value(1))
                .andExpect(jsonPath("$.drivers.total").value(1));
        mvc.perform(as(adminA, get("/api/v1/tenants/{t}/audit-events?action=DRIVER_ASSIGNED", tenantA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("RG-DSP-02 / RG-FLT-02 / RG-FLT-01 : contrôles bloquants à l'affectation")
    void assignmentChecks() throws Exception {
        String van = createVehicle(tenantA, adminA, "22222-A-1", "VAN");
        String truck = createVehicle(tenantA, adminA, "22222-A-2", "TRUCK");
        String driverId = createDriver(tenantA, adminA, driverEmployeeA, "B");
        String first = createMission(tenantA, dispatcherA, "PICKUP", "08:00", "11:00");
        String overlapping = createMission(tenantA, dispatcherA, "DELIVERY", "10:00", "12:00");
        String afternoon = createMission(tenantA, dispatcherA, "DELIVERY", "14:00", "16:00");

        assign(first, driverId, van).andExpect(status().isOk());
        // Même chauffeur sur un créneau qui chevauche : refusé.
        assign(overlapping, driverId, van).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSIGNMENT_CONFLICT"));
        // Créneau distinct : accepté.
        assign(afternoon, driverId, van).andExpect(status().isOk());
        // Permis B pour un camion : refusé.
        assign(overlapping, driverId, truck).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("LICENSE_CATEGORY_MISMATCH"));
        // Véhicule en maintenance : refusé.
        mvc.perform(as(adminA, post("/api/v1/tenants/{t}/vehicles/{v}/maintenance", tenantA, truck)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("MAINTENANCE"));
        String driver2 = createDriver(tenantA, adminA,
                tenants.requireMembership(tenantA, activeEmployee(tenantA, adminA, EmployeeRole.DRIVER)).employeeId(),
                "C");
        assign(overlapping, driver2, truck).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VEHICLE_NOT_ASSIGNABLE"));
    }

    @Test
    @DisplayName("RG-TR-12 : un autre tenant obtient 404, sans jeton 401, mauvais rôle 403")
    void tenantIsolationAndRoles() throws Exception {
        String vehicleId = createVehicle(tenantA, adminA, "33333-A-1", "VAN");
        String missionId = createMission(tenantA, dispatcherA, "PICKUP", null, null);

        // L'admin de B ne voit rien de A, même avec des identifiants valides.
        mvc.perform(as(adminB, get("/api/v1/tenants/{t}/vehicles/{v}", tenantA, vehicleId)))
                .andExpect(status().isNotFound());
        mvc.perform(as(adminB, get("/api/v1/tenants/{t}/vehicles/{v}", tenantB, vehicleId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mvc.perform(as(adminB, get("/api/v1/tenants/{t}/missions/{m}", tenantB, missionId)))
                .andExpect(status().isNotFound());
        mvc.perform(as(adminB, post("/api/v1/tenants/{t}/vehicles/{v}/maintenance", tenantB, vehicleId)))
                .andExpect(status().isNotFound());
        mvc.perform(as(adminB, get("/api/v1/tenants/{t}/vehicles", tenantB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        // Sans jeton : 401. Chauffeur sur la flotte : 403.
        mvc.perform(get("/api/v1/tenants/{t}/vehicles", tenantA)).andExpect(status().isUnauthorized());
        mvc.perform(as(driverUserA, get("/api/v1/tenants/{t}/vehicles", tenantA)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        // Le chauffeur ne voit pas une mission qui ne lui est pas affectée.
        createDriver(tenantA, adminA, driverEmployeeA, "B");
        mvc.perform(as(driverUserA, post("/api/v1/tenants/{t}/my-missions/{m}/accept", tenantA, missionId)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("RG-TR-50 : quota VEHICLES contrôlé côté serveur, libéré à l'archivage")
    void vehicleQuota() throws Exception {
        entitlements.save(SubscriptionEntitlement.fromOdoo(tenantB, "SUB-1", "STARTER", 1, "{}",
                "{\"vehicles\": 1}", Instant.now().minusSeconds(3600), null, null, EntitlementStatus.ACTIVE,
                Instant.now()));
        String first = createVehicle(tenantB, adminB, "44444-B-1", "VAN");
        mvc.perform(as(adminB, post("/api/v1/tenants/{t}/vehicles", tenantB)).content(vehicleJson("44444-B-2", "VAN")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("QUOTA_EXCEEDED"))
                .andExpect(jsonPath("$.metric").value("VEHICLES"));
        // Doublon d'immatriculation (normalisée) : 409.
        mvc.perform(as(adminB, post("/api/v1/tenants/{t}/vehicles", tenantB)).content(vehicleJson(" 44444-b-1", "VAN")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLATE_ALREADY_EXISTS"));

        mvc.perform(as(adminB, post("/api/v1/tenants/{t}/vehicles/{v}/archive", tenantB, first)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OUT_OF_SERVICE"));
        createVehicle(tenantB, adminB, "44444-B-2", "VAN");
        mvc.perform(as(adminB, get("/api/v1/tenants/{t}/subscription/usage", tenantB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].metric").value("VEHICLES"))
                .andExpect(jsonPath("$[0].used").value(1))
                .andExpect(jsonPath("$[0].limit").value(1));
    }

    @Test
    @DisplayName("US-DRV-11 : une panne déclarée met le véhicule hors service")
    void breakdownPutsVehicleOutOfService() throws Exception {
        String vehicleId = createVehicle(tenantA, adminA, "55555-A-1", "VAN");
        createDriver(tenantA, adminA, driverEmployeeA, "B");
        mvc.perform(as(driverUserA, post("/api/v1/tenants/{t}/incidents", tenantA))
                        .content("{\"type\":\"BREAKDOWN\",\"description\":\"Moteur\",\"vehicleId\":\"" + vehicleId + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"));

        // L'écouteur fleet s'exécute après validation de la transaction (asynchrone).
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                mvc.perform(as(adminA, get("/api/v1/tenants/{t}/vehicles/{v}", tenantA, vehicleId)))
                        .andExpect(jsonPath("$.status").value("OUT_OF_SERVICE")));

        String incidentId = JSON.readTree(mvc.perform(as(dispatcherA, get("/api/v1/tenants/{t}/incidents", tenantA)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .get("content").get(0).get("id").asString();
        mvc.perform(as(dispatcherA, post("/api/v1/tenants/{t}/incidents/{i}/resolve", tenantA, incidentId))
                        .content("{\"note\":\"Véhicule remorqué, réparé\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));
    }

    @Test
    @DisplayName("RG-FLT-04 / RG-TR-42 : une version périmée est refusée (409)")
    void staleVersionIsRejected() throws Exception {
        String vehicleId = createVehicle(tenantA, adminA, "66666-A-1", "VAN");
        String body = "{\"maxWeightKg\":900,\"maxVolumeM3\":10,\"version\":%d}";
        mvc.perform(as(adminA, org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/v1/tenants/{t}/vehicles/{v}", tenantA, vehicleId)).content(body.formatted(0)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));
        mvc.perform(as(adminA, org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/v1/tenants/{t}/vehicles/{v}", tenantA, vehicleId)).content(body.formatted(0)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_VERSION"));
    }

    // ---------------------------------------------------------------- Outils

    private UUID[] registerActiveCarrier(String name) {
        String email = "admin-" + UUID.randomUUID() + "@example.test";
        var registration = carriers.register(new RegisterCarrier(email, "motdepasse42", "Admin", name, null, "fr",
                name + " SARL", name));
        tenants.approve(registration.tenantId(), "ODOO-" + UUID.randomUUID());
        return new UUID[]{registration.tenantId(), registration.userId()};
    }

    /** Invite un employé puis active son appartenance (équivalent de l'activation du compte invité). */
    private UUID activeEmployee(UUID tenantId, UUID admin, EmployeeRole role) {
        var employee = tenants.inviteEmployee(admin, tenantId, new InviteEmployee(
                role.name().toLowerCase() + "-" + UUID.randomUUID() + "@example.test", role, null, "fr"));
        tenants.activatePendingMemberships(employee.userId());
        return employee.userId();
    }

    private String createVehicle(UUID tenantId, UUID user, String plate, String type) throws Exception {
        return idOf(mvc.perform(as(user, post("/api/v1/tenants/{t}/vehicles", tenantId)).content(vehicleJson(plate, type)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private static String vehicleJson(String plate, String type) {
        return """
                {"plateNumber":"%s","type":"%s","maxWeightKg":1000,"maxVolumeM3":12,
                 "insuranceExpiry":"%s","inspectionExpiry":"%s"}""".formatted(plate, type,
                LocalDate.now().plusYears(1), LocalDate.now().plusMonths(6));
    }

    private String createDriver(UUID tenantId, UUID user, UUID employeeId, String category) throws Exception {
        return idOf(mvc.perform(as(user, post("/api/v1/tenants/{t}/drivers", tenantId)).content("""
                        {"employeeId":"%s","licenseNumber":"L-%s","licenseCategories":["%s"],
                         "licenseExpiry":"%s","skills":["fragile"]}""".formatted(employeeId,
                        UUID.randomUUID().toString().substring(0, 6), category, LocalDate.now().plusYears(3))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private String createMission(UUID tenantId, UUID user, String type, String from, String to) throws Exception {
        String window = from == null ? "" : ",\"windowStart\":\"%sT%s:00Z\",\"windowEnd\":\"%sT%s:00Z\""
                .formatted(tomorrow, from, tomorrow, to);
        return idOf(mvc.perform(as(user, post("/api/v1/tenants/{t}/missions", tenantId))
                        .content("{\"type\":\"%s\",\"scheduledDate\":\"%s\"%s}".formatted(type, tomorrow, window)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PLANNED"))
                .andReturn().getResponse().getContentAsString());
    }

    private org.springframework.test.web.servlet.ResultActions assign(String missionId, String driverId,
                                                                      String vehicleId) throws Exception {
        return mvc.perform(as(dispatcherA, post("/api/v1/tenants/{t}/missions/{m}/assign", tenantA, missionId))
                .content("{\"driverId\":\"" + driverId + "\",\"vehicleId\":\"" + vehicleId + "\"}"));
    }

    private static MockHttpServletRequestBuilder as(UUID userId, MockHttpServletRequestBuilder request) {
        RequestPostProcessor token = jwt().jwt(j -> j.subject(userId.toString()));
        return request.with(token).contentType(MediaType.APPLICATION_JSON);
    }

    private static String idOf(String json) {
        JsonNode node = JSON.readTree(json);
        return node.get("id").asString();
    }
}
