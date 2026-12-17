package org.saas.logisphere.audit.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.BaseEntity;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/** Entrée du journal d'audit, en ajout seul. tenant_id nul pour une action globale. */
@Entity
@Table(name = "audit_event", schema = "audit")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuditEvent extends BaseEntity {

    @Column(name = "tenant_id", updatable = false)
    private UUID tenantId;

    @Column(name = "actor_user_id", updatable = false)
    private UUID actorUserId;

    @Column(name = "action", nullable = false, length = 50, updatable = false)
    private String action;

    @Column(name = "entity_type", length = 50, updatable = false)
    private String entityType;

    @Column(name = "entity_id", updatable = false)
    private UUID entityId;

    @Column(name = "correlation_id", length = 64, updatable = false)
    private String correlationId;

    @Column(name = "ip_address", length = 45, updatable = false)
    private String ipAddress;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "details", columnDefinition = "jsonb", updatable = false)
    private String details;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    private AuditEvent(UUID tenantId, UUID actorUserId, String action, String entityType, UUID entityId,
                       String correlationId, String ipAddress, String detailsJson, Instant occurredAt) {
        super(Ids.newId());
        this.tenantId = tenantId;
        this.actorUserId = actorUserId;
        this.action = Objects.requireNonNull(action, "action");
        this.entityType = entityType;
        this.entityId = entityId;
        this.correlationId = correlationId;
        this.ipAddress = ipAddress;
        this.details = detailsJson;
        this.occurredAt = Objects.requireNonNull(occurredAt, "occurredAt");
    }

    public static AuditEvent record(UUID tenantId, UUID actorUserId, String action, String entityType, UUID entityId,
                                    String correlationId, String ipAddress, String detailsJson, Instant occurredAt) {
        return new AuditEvent(tenantId, actorUserId, action, entityType, entityId, correlationId, ipAddress,
                detailsJson, occurredAt);
    }
}
