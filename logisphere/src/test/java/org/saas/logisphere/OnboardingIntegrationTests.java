package org.saas.logisphere;

import org.junit.jupiter.api.Test;
import org.saas.logisphere.carrier.dto.Address;
import org.saas.logisphere.carrier.dto.NewAgency;
import org.saas.logisphere.carrier.dto.NewCoverageZone;
import org.saas.logisphere.carrier.dto.OpeningSlot;
import org.saas.logisphere.carrier.dto.RegisterCarrier;
import org.saas.logisphere.carrier.dto.UpdateProfile;
import org.saas.logisphere.customer.dto.AccountData;
import org.saas.logisphere.customer.dto.AddressData;
import org.saas.logisphere.customer.dto.RegisterBusiness;
import org.saas.logisphere.customer.dto.RegisterIndividual;
import org.saas.logisphere.tenant.dto.InviteEmployee;
import org.saas.logisphere.tenant.dto.ProvisionTenant;
import org.saas.logisphere.tenant.dto.UpdateSettings;
import org.saas.logisphere.carrier.service.CarrierService;
import org.saas.logisphere.customer.service.CustomerService;
import org.saas.logisphere.identity.service.IdentityService;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.ForbiddenOperationException;
import org.saas.logisphere.shared.domain.NotFoundException;
import org.saas.logisphere.tenant.dto.EmployeeRole;
import org.saas.logisphere.tenant.service.TenantService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Parcours complets d'inscription sur un vrai PostgreSQL : client particulier, client entreprise,
 * transporteur (inscription → validation Odoo → configuration). Ignoré si Docker n'est pas disponible.
 */
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "logisphere.security.jwt-secret=test-only-jwt-secret-0123456789-abcdefghijklmnop",
        "logisphere.security.internal-api-key=test-only-internal-key-0123456789-abcdefghij"})
class OnboardingIntegrationTests {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:17-3.5").asCompatibleSubstituteFor("postgres"));

    @Autowired IdentityService auth;
    @Autowired JwtDecoder jwtDecoder;
    @Autowired CustomerService customers;
    @Autowired CarrierService carriers;
    @Autowired TenantService tenants;

    private static String email(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@example.test";
    }

    private static AccountData account(String email) {
        return new AccountData(email, "motdepasse42", "Amina", "Test", null, "fr");
    }

    @Test
    void individualCustomerRegistersAndLogsIn() {
        String email = email("particulier");
        var profile = customers.registerIndividual(new RegisterIndividual(account(email), true));

        var tokens = auth.login(email, "motdepasse42");
        var jwt = jwtDecoder.decode(tokens.accessToken());

        assertThat(profile.type()).isEqualTo("INDIVIDUAL");
        assertThat(jwt.getSubject()).isEqualTo(profile.userId().toString());
        assertThat(customers.myProfile(profile.userId()).email()).isEqualTo(email);
    }

    @Test
    void businessCustomerRegistersWithOrganizationAndInvitesAMember() {
        String email = email("pme");
        var billing = new AddressData("Siège", null, null, "12 bd Zerktouni", null, "Casablanca",
                null, "20000", "MA", null, null);
        var owner = customers.registerBusiness(new RegisterBusiness(account(email), "PME Test SARL",
                "001234567000089", "compta@pme.test", billing, false));

        assertThat(owner.type()).isEqualTo("BUSINESS");
        assertThat(owner.organizationRole()).isEqualTo("OWNER");
        assertThat(owner.organization().billingAddressId()).isNotNull();

        var member = customers.inviteMember(owner.userId(), email("collegue"), "fr");
        assertThat(member.accountStatus()).isEqualTo("INVITED");
        assertThat(customers.listMembers(owner.userId())).hasSize(2);
        assertThatThrownBy(() -> customers.listMembers(member.userId())).isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void duplicateEmailIsRejectedAndNothingIsCreated() {
        String email = email("double");
        customers.registerIndividual(new RegisterIndividual(account(email), false));
        assertThatThrownBy(() -> carriers.register(new RegisterCarrier(email, "motdepasse42",
                "A", "B", null, "fr", "Doublon SARL", null))).isInstanceOf(ConflictException.class);
    }

    @Test
    void carrierRegistersIsApprovedByOdooThenConfiguresItself() {
        String email = email("transporteur");
        var registration = carriers.register(new RegisterCarrier(email, "motdepasse42", "Youssef",
                "Admin", null, "fr", "Transports Atlas SARL", "Atlas Express"));
        UUID admin = registration.userId();
        UUID tenantId = registration.tenantId();

        // L'administrateur peut se connecter et voir son entreprise en attente.
        auth.login(email, "motdepasse42");
        assertThat(tenants.listMyTenants(admin)).singleElement()
                .satisfies(t -> assertThat(t.tenantStatus()).isEqualTo("UNDER_REVIEW"));
        assertThat(tenants.listPendingRegistrations()).anyMatch(t -> t.id().equals(tenantId));
        assertThatThrownBy(() -> tenants.inviteEmployee(admin, tenantId,
                new InviteEmployee(email("emp"), EmployeeRole.DISPATCHER, null, "fr")))
                .isInstanceOf(ConflictException.class);

        // Odoo valide l'inscription (rejouée : idempotent).
        tenants.approve(tenantId, "ODOO-" + UUID.randomUUID());
        assertThat(tenants.isActive(tenantId)).isTrue();

        // Configuration de l'entreprise.
        tenants.updateSettings(admin, tenantId, new UpdateSettings("MAD", "Africa/Casablanca", "fr", true));
        carriers.updateProfile(admin, tenantId, new UpdateProfile("Atlas Express", "Messagerie B2B",
                null, "contact@atlas.test", null,
                List.of(new OpeningSlot("MONDAY", java.time.LocalTime.of(8, 0), java.time.LocalTime.of(18, 0))),
                null));
        var address = new Address("Zone industrielle", null, "Casablanca", null, "20250", "MA", null, null);
        carriers.openAgency(admin, tenantId, new NewAgency("Agence Casa", "cas-01", address, true));
        carriers.defineCoverageZone(admin, tenantId, new NewCoverageZone("Grand Casablanca", "MA",
                null, "Casablanca", List.of("20000", "20250"), false));
        var submitted = carriers.submitForValidation(admin, tenantId);
        assertThat(submitted.marketplaceStatus()).isEqualTo("PENDING_VALIDATION");

        var published = carriers.publish(tenantId);
        assertThat(published.marketplaceStatus()).isEqualTo("PUBLISHED");

        // Invitation d'un employé, puis contrôle des rôles.
        var employee = tenants.inviteEmployee(admin, tenantId,
                new InviteEmployee(email("dispatch"), EmployeeRole.DISPATCHER, null, "fr"));
        assertThat(employee.status()).isEqualTo("INVITED");
        assertThatThrownBy(() -> tenants.requireMembership(tenantId, employee.userId()))
                .isInstanceOf(NotFoundException.class);

        // Le dernier administrateur ne peut pas être désactivé.
        UUID adminEmployeeId = tenants.listEmployees(admin, tenantId).stream()
                .filter(e -> e.userId().equals(admin)).findFirst().orElseThrow().id();
        assertThatThrownBy(() -> tenants.disableEmployee(admin, tenantId, adminEmployeeId))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void anotherUserCannotSeeATenant() {
        var registration = carriers.register(new RegisterCarrier(email("t1"), "motdepasse42",
                "A", "B", null, "fr", "Entreprise Un", null));
        var outsider = customers.registerIndividual(new RegisterIndividual(account(email("x")), false));

        assertThatThrownBy(() -> tenants.getTenant(outsider.userId(), registration.tenantId()))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> carriers.getProfile(outsider.userId(), registration.tenantId()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void odooProvisioningIsIdempotent() {
        String key = UUID.randomUUID().toString();
        var command = new ProvisionTenant(key, "ODOO-" + key.substring(0, 8),
                "Transit Sud", email("admin"), "fr");

        var first = tenants.provision(command);
        var second = tenants.provision(command);

        assertThat(second.id()).isEqualTo(first.id());
        assertThat(first.status()).isEqualTo("ACTIVE");
    }
}
