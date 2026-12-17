package org.saas.logisphere.tenant.infrastructure.entity;

import org.saas.logisphere.tenant.dto.EmployeeRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.LifecycleStatus;
import org.saas.logisphere.shared.domain.TenantOwned;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Appartenance d'un utilisateur global à un tenant, avec un rôle et un périmètre d'agence.
 * Un utilisateur peut appartenir à plusieurs tenants ; une seule appartenance par couple tenant/utilisateur.
 */
@Entity
@Table(name = "employee", schema = "tenant",
        uniqueConstraints = @UniqueConstraint(name = "uq_employee_tenant_user", columnNames = {"tenant_id", "user_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Employee extends AuditableEntity implements TenantOwned {

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    /** Agence de rattachement (module carrier), nulle pour un périmètre tenant entier. */
    @Column(name = "agency_id")
    private UUID agencyId;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 30)
    private EmployeeRole role;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private EmployeeStatus status;

    @Column(name = "invited_at", nullable = false)
    private Instant invitedAt;

    @Column(name = "joined_at")
    private Instant joinedAt;

    private Employee(UUID tenantId, UUID userId, EmployeeRole role, UUID agencyId, Instant invitedAt) {
        super(Ids.newId());
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
        this.userId = Objects.requireNonNull(userId, "userId");
        this.role = Objects.requireNonNull(role, "role");
        this.agencyId = agencyId;
        this.invitedAt = Objects.requireNonNull(invitedAt, "invitedAt");
        this.status = EmployeeStatus.INVITED;
    }

    public static Employee invite(UUID tenantId, UUID userId, EmployeeRole role, UUID agencyId, Instant at) {
        return new Employee(tenantId, userId, role, agencyId, at);
    }

    /** Fondateur du tenant (inscription du transporteur) : ADMIN directement actif. */
    public static Employee founder(UUID tenantId, UUID userId, Instant at) {
        Employee employee = new Employee(tenantId, userId, EmployeeRole.ADMIN, null, at);
        employee.acceptInvitation(at);
        return employee;
    }

    public boolean isInvited() {
        return status == EmployeeStatus.INVITED;
    }

    public boolean isActiveAdmin() {
        return status == EmployeeStatus.ACTIVE && role == EmployeeRole.ADMIN;
    }

    public void acceptInvitation(Instant at) {
        status = LifecycleStatus.transition(status, EmployeeStatus.ACTIVE);
        joinedAt = Objects.requireNonNull(at);
    }

    public void reactivate(Instant at) {
        status = LifecycleStatus.transition(status, EmployeeStatus.ACTIVE);
        if (joinedAt == null) {
            joinedAt = Objects.requireNonNull(at);
        }
    }

    public void disable() {
        status = LifecycleStatus.transition(status, EmployeeStatus.DISABLED);
    }

    public void changeRole(EmployeeRole role, UUID agencyId) {
        this.role = Objects.requireNonNull(role, "role");
        this.agencyId = agencyId;
    }

    public boolean isActive() {
        return status == EmployeeStatus.ACTIVE;
    }
}
