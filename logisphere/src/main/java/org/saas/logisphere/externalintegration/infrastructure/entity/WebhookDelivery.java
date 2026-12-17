package org.saas.logisphere.externalintegration.infrastructure.entity;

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

/** Envoi d'un événement à un abonné ; unique par (abonnement, événement) pour éviter les doublons. */
@Entity
@Table(name = "webhook_delivery", schema = "externalintegration",
        uniqueConstraints = @UniqueConstraint(name = "uq_webhook_delivery", columnNames = {"subscription_id", "event_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WebhookDelivery extends AuditableEntity {

    public static final int MAX_ATTEMPTS = 8;

    @Column(name = "subscription_id", nullable = false, updatable = false)
    private UUID subscriptionId;

    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "event_type", nullable = false, length = 60, updatable = false)
    private String eventType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private DeliveryStatus status;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "last_response_code")
    private Integer lastResponseCode;

    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    private WebhookDelivery(UUID subscriptionId, UUID eventId, String eventType) {
        super(Ids.newId());
        this.subscriptionId = Objects.requireNonNull(subscriptionId, "subscriptionId");
        this.eventId = Objects.requireNonNull(eventId, "eventId");
        this.eventType = Objects.requireNonNull(eventType, "eventType");
        this.status = DeliveryStatus.PENDING;
    }

    public static WebhookDelivery schedule(UUID subscriptionId, UUID eventId, String eventType) {
        return new WebhookDelivery(subscriptionId, eventId, eventType);
    }

    public void recordAttempt(int responseCode, Instant at) {
        attempts++;
        lastResponseCode = responseCode;
        lastAttemptAt = at;
        if (responseCode >= 200 && responseCode < 300) {
            status = DeliveryStatus.DELIVERED;
        } else {
            status = attempts >= MAX_ATTEMPTS ? DeliveryStatus.DEAD : DeliveryStatus.FAILED;
        }
    }
}
