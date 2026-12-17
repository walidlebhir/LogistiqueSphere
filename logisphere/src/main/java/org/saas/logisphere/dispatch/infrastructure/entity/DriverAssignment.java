package org.saas.logisphere.dispatch.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.saas.logisphere.dispatch.dto.AssignmentStatus;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.LifecycleStatus;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Affectation chauffeur + véhicule à une mission : PROPOSED → ACCEPTED | DECLINED, puis éventuellement REVOKED.
 * L'historique des réaffectations est conservé (jamais supprimé). Modifiée uniquement via {@link Mission}.
 */
@Entity
@Table(name = "driver_assignment", schema = "dispatch")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DriverAssignment extends AuditableEntity {

    @Column(name = "driver_id", nullable = false, updatable = false)
    private UUID driverId;

    @Column(name = "vehicle_id", updatable = false)
    private UUID vehicleId;

    /** Employé (dispatcher / admin) qui a fait l'affectation. */
    @Column(name = "assigned_by", updatable = false)
    private UUID assignedBy;

    @Column(name = "assigned_at", nullable = false, updatable = false)
    private Instant assignedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private AssignmentStatus status;

    /** Réponse du chauffeur (acceptation ou refus). */
    @Column(name = "responded_at")
    private Instant respondedAt;

    @Column(name = "decline_reason", length = 200)
    private String declineReason;

    DriverAssignment(UUID driverId, UUID vehicleId, UUID assignedBy, Instant assignedAt) {
        super(Ids.newId());
        this.driverId = Objects.requireNonNull(driverId, "driverId");
        this.vehicleId = vehicleId;
        this.assignedBy = assignedBy;
        this.assignedAt = Objects.requireNonNull(assignedAt, "assignedAt");
        this.status = AssignmentStatus.PROPOSED;
    }

    void accept(Instant at) {
        status = LifecycleStatus.transition(status, AssignmentStatus.ACCEPTED);
        respondedAt = at;
    }

    void decline(Instant at, String reason) {
        status = LifecycleStatus.transition(status, AssignmentStatus.DECLINED);
        respondedAt = at;
        declineReason = reason;
    }

    void revoke() {
        status = LifecycleStatus.transition(status, AssignmentStatus.REVOKED);
    }
}
