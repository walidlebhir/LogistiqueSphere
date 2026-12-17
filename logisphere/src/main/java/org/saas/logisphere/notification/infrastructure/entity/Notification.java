package org.saas.logisphere.notification.infrastructure.entity;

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
 * Notification à envoyer à un utilisateur. {@code deduplicationKey} (ex. événement + destinataire + canal)
 * est unique : un événement rejoué ne produit pas de second envoi.
 */
@Entity
@Table(name = "notification", schema = "notification")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification extends AuditableEntity {

    public static final int MAX_ATTEMPTS = 5;

    @Column(name = "recipient_user_id", nullable = false, updatable = false)
    private UUID recipientUserId;

    @Column(name = "tenant_id", updatable = false)
    private UUID tenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, length = 10, updatable = false)
    private NotificationChannel channel;

    @Column(name = "template_code", nullable = false, length = 60, updatable = false)
    private String templateCode;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", columnDefinition = "jsonb", updatable = false)
    private String payload;

    @Column(name = "deduplication_key", nullable = false, unique = true, length = 150, updatable = false)
    private String deduplicationKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private NotificationStatus status;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "sent_at")
    private Instant sentAt;

    private Notification(UUID recipientUserId, UUID tenantId, NotificationChannel channel, String templateCode,
                         String payloadJson, String deduplicationKey) {
        super(Ids.newId());
        this.recipientUserId = Objects.requireNonNull(recipientUserId, "recipientUserId");
        this.tenantId = tenantId;
        this.channel = Objects.requireNonNull(channel, "channel");
        this.templateCode = Objects.requireNonNull(templateCode, "templateCode");
        this.payload = payloadJson;
        this.deduplicationKey = Objects.requireNonNull(deduplicationKey, "deduplicationKey");
        this.status = NotificationStatus.PENDING;
    }

    public static Notification request(UUID recipientUserId, UUID tenantId, NotificationChannel channel,
                                       String templateCode, String payloadJson, String deduplicationKey) {
        return new Notification(recipientUserId, tenantId, channel, templateCode, payloadJson, deduplicationKey);
    }

    public void markSent(Instant at) {
        if (status == NotificationStatus.SENT) {
            return;
        }
        attempts++;
        status = NotificationStatus.SENT;
        sentAt = Objects.requireNonNull(at);
    }

    public void recordFailure(String error) {
        if (status == NotificationStatus.SENT) {
            throw new DomainException("Notification déjà envoyée");
        }
        attempts++;
        lastError = error == null ? null : error.substring(0, Math.min(error.length(), 500));
        status = attempts >= MAX_ATTEMPTS ? NotificationStatus.FAILED : NotificationStatus.PENDING;
    }
}
