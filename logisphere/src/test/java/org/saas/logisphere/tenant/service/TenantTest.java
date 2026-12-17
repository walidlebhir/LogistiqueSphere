package org.saas.logisphere.tenant.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.InvalidStateTransitionException;
import org.saas.logisphere.tenant.dto.EmployeeRole;
import org.saas.logisphere.tenant.infrastructure.entity.Employee;
import org.saas.logisphere.tenant.infrastructure.entity.SuspensionReason;
import org.saas.logisphere.tenant.infrastructure.entity.Tenant;
import org.saas.logisphere.tenant.infrastructure.entity.TenantSettings;
import org.saas.logisphere.tenant.infrastructure.entity.TenantStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TenantTest {

    private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");

    @Test
    void selfRegistrationWaitsForOdooApproval() {
        Tenant tenant = Tenant.register("Transports Atlas", NOW);

        assertThat(tenant.getStatus()).isEqualTo(TenantStatus.UNDER_REVIEW);
        assertThat(tenant.getOdooRef()).isNull();
        assertThat(tenant.acceptsNewBookings()).isFalse();
        assertThat(tenant.getSettings()).isEqualTo(TenantSettings.defaults());

        tenant.approve("ODOO-42", NOW);

        assertThat(tenant.getStatus()).isEqualTo(TenantStatus.ACTIVE);
        assertThat(tenant.getOdooRef()).isEqualTo("ODOO-42");
        assertThat(tenant.getActivatedAt()).isEqualTo(NOW);
    }

    @Test
    void approvalIsIdempotent() {
        Tenant tenant = Tenant.register("Transports Atlas", NOW);
        tenant.approve("ODOO-42", NOW);
        tenant.approve("ODOO-42", NOW.plusSeconds(10));
        assertThat(tenant.getActivatedAt()).isEqualTo(NOW);
    }

    @Test
    void rejectionThenResubmission() {
        Tenant tenant = Tenant.register("Transports Atlas", NOW);
        tenant.reject("ICE manquant");
        assertThat(tenant.getStatus()).isEqualTo(TenantStatus.DRAFT);
        assertThat(tenant.getRejectionReason()).isEqualTo("ICE manquant");

        tenant.rename("Transports Atlas SARL");
        tenant.resubmit(NOW.plusSeconds(60));

        assertThat(tenant.getStatus()).isEqualTo(TenantStatus.UNDER_REVIEW);
        assertThat(tenant.getRejectionReason()).isNull();
        assertThatThrownBy(() -> tenant.reject(" ")).isInstanceOf(DomainException.class);
    }

    @Test
    void cannotApproveARejectedRegistrationWithoutResubmission() {
        Tenant tenant = Tenant.register("Transports Atlas", NOW);
        tenant.reject("Doublon");
        assertThatThrownBy(() -> tenant.approve("ODOO-1", NOW)).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void validatedNameIsManagedInOdoo() {
        Tenant tenant = Tenant.provision("ODOO-7", "Atlas", UUID.randomUUID().toString());
        assertThatThrownBy(() -> tenant.rename("Autre")).isInstanceOf(ConflictException.class);
    }

    @Test
    void settingsAreValidated() {
        Tenant tenant = Tenant.register("Atlas", NOW);
        tenant.updateSettings(new TenantSettings("EUR", "Europe/Paris", "en", true));
        assertThat(tenant.getSettings().defaultCurrency()).isEqualTo("EUR");

        assertThatThrownBy(() -> new TenantSettings("MAD", "Mars/Olympus", "fr", false))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new TenantSettings("MAD", "Africa/Casablanca", "de", false))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void founderIsAnActiveAdmin() {
        Employee founder = Employee.founder(UUID.randomUUID(), UUID.randomUUID(), NOW);
        assertThat(founder.isActiveAdmin()).isTrue();
        assertThat(founder.getJoinedAt()).isEqualTo(NOW);
    }

    @Test
    void roleRules() {
        TenantRoles rules = new TenantRoles();
        assertThat(rules.isAllowed(EmployeeRole.ADMIN, List.of(EmployeeRole.SALES))).isTrue();
        assertThat(rules.isAllowed(EmployeeRole.SALES, List.of(EmployeeRole.SALES))).isTrue();
        assertThat(rules.isAllowed(EmployeeRole.DRIVER, List.of(EmployeeRole.SALES))).isFalse();
        assertThat(rules.isAllowed(EmployeeRole.DRIVER, List.of())).isTrue();
    }

    @Test
    @DisplayName("RG-LFA-02 : suspension, réactivation et clôture sont rejouables sans effet")
    void lifecycleActionsAreReplayable() {
        Tenant tenant = Tenant.provision("ODOO-9", "Atlas", UUID.randomUUID().toString());
        tenant.activate(NOW);
        tenant.activate(NOW.plusSeconds(5));
        assertThat(tenant.getActivatedAt()).isEqualTo(NOW);

        tenant.suspend(NOW.plusSeconds(60), SuspensionReason.UNPAID);
        tenant.suspend(NOW.plusSeconds(120), SuspensionReason.UNPAID);
        assertThat(tenant.getStatus()).isEqualTo(TenantStatus.SUSPENDED);
        assertThat(tenant.getSuspendedAt()).isEqualTo(NOW.plusSeconds(60));
        assertThat(tenant.getSuspensionReason()).isEqualTo(SuspensionReason.UNPAID);
        assertThat(tenant.acceptsNewBookings()).isFalse();

        tenant.activate(NOW.plusSeconds(300));
        assertThat(tenant.getStatus()).isEqualTo(TenantStatus.ACTIVE);
        assertThat(tenant.getSuspensionReason()).isNull();
        assertThat(tenant.getActivatedAt()).isEqualTo(NOW);

        tenant.close(NOW.plusSeconds(600));
        tenant.close(NOW.plusSeconds(700));
        assertThat(tenant.getStatus()).isEqualTo(TenantStatus.CLOSED);
        assertThat(tenant.getClosedAt()).isEqualTo(NOW.plusSeconds(600));
        assertThatThrownBy(() -> tenant.activate(NOW.plusSeconds(800)))
                .isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    @DisplayName("Un tenant en attente de validation ne peut pas être suspendu")
    void cannotSuspendATenantUnderReview() {
        Tenant tenant = Tenant.register("Atlas", NOW);
        assertThatThrownBy(() -> tenant.suspend(NOW, SuspensionReason.SANCTION))
                .isInstanceOf(InvalidStateTransitionException.class);
    }
}
