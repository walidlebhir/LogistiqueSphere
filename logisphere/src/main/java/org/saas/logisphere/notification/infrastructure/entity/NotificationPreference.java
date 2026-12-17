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

/** Préférence d'un utilisateur : accepte-t-il ce type d'événement sur ce canal. */
@Entity
@Table(name = "notification_preference", schema = "notification",
        uniqueConstraints = @UniqueConstraint(name = "uq_notification_preference",
                columnNames = {"user_id", "channel", "event_type"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationPreference extends AuditableEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, length = 10, updatable = false)
    private NotificationChannel channel;

    @Column(name = "event_type", nullable = false, length = 60, updatable = false)
    private String eventType;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    private NotificationPreference(UUID userId, NotificationChannel channel, String eventType, boolean enabled) {
        super(Ids.newId());
        this.userId = Objects.requireNonNull(userId, "userId");
        this.channel = Objects.requireNonNull(channel, "channel");
        this.eventType = Objects.requireNonNull(eventType, "eventType");
        this.enabled = enabled;
    }

    public static NotificationPreference of(UUID userId, NotificationChannel channel, String eventType, boolean enabled) {
        return new NotificationPreference(userId, channel, eventType, enabled);
    }

    public void toggle(boolean enabled) {
        this.enabled = enabled;
    }
}
