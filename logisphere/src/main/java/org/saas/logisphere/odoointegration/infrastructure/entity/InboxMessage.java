package org.saas.logisphere.odoointegration.infrastructure.entity;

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

/**
 * Inbox : chaque message reçu d'Odoo (provisioning, droits, conformité) est enregistré avec son identifiant
 * d'émission ; la contrainte unique (source, message_id) rend le traitement idempotent.
 */
@Entity
@Table(name = "inbox_message", schema = "odoointegration",
        uniqueConstraints = @UniqueConstraint(name = "uq_inbox_source_message", columnNames = {"source", "message_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InboxMessage extends BaseEntity {

    @Column(name = "source", nullable = false, length = 30, updatable = false)
    private String source;

    @Column(name = "message_id", nullable = false, length = 100, updatable = false)
    private String messageId;

    @Column(name = "message_type", nullable = false, length = 60, updatable = false)
    private String messageType;

    @Column(name = "correlation_id", length = 64, updatable = false)
    private String correlationId;

    @Column(name = "received_at", nullable = false, updatable = false)
    private Instant receivedAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    private InboxMessage(String source, String messageId, String messageType, String correlationId, Instant receivedAt) {
        super(Ids.newId());
        this.source = Objects.requireNonNull(source, "source");
        this.messageId = Objects.requireNonNull(messageId, "messageId");
        this.messageType = Objects.requireNonNull(messageType, "messageType");
        this.correlationId = correlationId;
        this.receivedAt = Objects.requireNonNull(receivedAt, "receivedAt");
    }

    public static InboxMessage receive(String source, String messageId, String messageType, String correlationId,
                                       Instant receivedAt) {
        return new InboxMessage(source, messageId, messageType, correlationId, receivedAt);
    }

    public void markProcessed(Instant at) {
        this.processedAt = Objects.requireNonNull(at);
    }
}
