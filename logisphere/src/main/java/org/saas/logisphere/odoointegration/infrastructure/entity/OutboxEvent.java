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
 * Outbox transactionnelle : l'événement est écrit dans la même transaction que le changement métier,
 * puis envoyé (Odoo, PSP, partenaires) avec retries et backoff. Après {@link #MAX_ATTEMPTS} échecs : DEAD.
 */
@Entity
@Table(name = "outbox_event", schema = "odoointegration")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OutboxEvent extends BaseEntity {

    public static final int MAX_ATTEMPTS = 10;

    @Column(name = "aggregate_type", nullable = false, length = 50, updatable = false)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false, updatable = false)
    private UUID aggregateId;

    @Column(name = "event_type", nullable = false, length = 50, updatable = false)
    private String eventType;

    @Column(name = "event_version", nullable = false, updatable = false)
    private int eventVersion;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = false, columnDefinition = "jsonb", updatable = false)
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private OutboxStatus status;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    /** Identifiant de corrélation propagé à Odoo (RG-TR-44). */
    @Column(name = "correlation_id", length = 64, updatable = false)
    private String correlationId;

    private OutboxEvent(String aggregateType, UUID aggregateId, String eventType, int eventVersion,
                        String payloadJson, Instant now) {
        super(Ids.newId());
        this.aggregateType = Objects.requireNonNull(aggregateType, "aggregateType");
        this.aggregateId = Objects.requireNonNull(aggregateId, "aggregateId");
        this.eventType = Objects.requireNonNull(eventType, "eventType");
        this.eventVersion = eventVersion;
        this.payload = Objects.requireNonNull(payloadJson, "payload");
        this.status = OutboxStatus.PENDING;
        this.createdAt = Objects.requireNonNull(now, "now");
        this.nextAttemptAt = now;
    }

    public static OutboxEvent append(String aggregateType, UUID aggregateId, String eventType, int eventVersion,
                                     String payloadJson, Instant now) {
        return new OutboxEvent(aggregateType, aggregateId, eventType, eventVersion, payloadJson, now);
    }

    /** Variante avec identifiant de corrélation (celui de la requête d'origine, sinon un nouveau). */
    public static OutboxEvent append(String aggregateType, UUID aggregateId, String eventType, int eventVersion,
                                     String payloadJson, String correlationId, Instant now) {
        OutboxEvent event = new OutboxEvent(aggregateType, aggregateId, eventType, eventVersion, payloadJson, now);
        event.correlationId = correlationId;
        return event;
    }

    /**
     * Réserve l'événement pour un envoi : repousse {@code next_attempt_at} pendant la durée du bail, pour
     * qu'une autre instance ne l'envoie pas en même temps. Si l'instance s'arrête pendant l'envoi, l'événement
     * redevient éligible à la fin du bail (envoi « au moins une fois », Odoo déduplique par identifiant).
     */
    public void lease(Instant until) {
        if (isFinal()) {
            throw new DomainException("Événement déjà finalisé : " + status);
        }
        nextAttemptAt = Objects.requireNonNull(until);
    }

    /** Refus définitif du destinataire (contrat invalide, 4xx) : inutile de réessayer, alerte immédiate. */
    public void markDead(String error) {
        if (status == OutboxStatus.SENT) {
            throw new DomainException("Événement déjà envoyé");
        }
        attempts++;
        lastError = truncate(error);
        status = OutboxStatus.DEAD;
    }

    /** Relance manuelle d'un événement DEAD ou en échec (après correction côté Odoo). */
    public void retryNow(Instant now) {
        if (status == OutboxStatus.SENT) {
            throw new DomainException("Événement déjà envoyé");
        }
        status = OutboxStatus.PENDING;
        attempts = 0;
        nextAttemptAt = Objects.requireNonNull(now);
    }

    public boolean isFinal() {
        return status == OutboxStatus.SENT || status == OutboxStatus.DEAD;
    }

    private static String truncate(String error) {
        return error == null ? null : error.substring(0, Math.min(error.length(), 500));
    }

    public void markSent(Instant at) {
        status = OutboxStatus.SENT;
        sentAt = Objects.requireNonNull(at);
    }

    /** Échec d'envoi sans gigue (tests, relance déterministe). */
    public void recordFailure(String error, Instant now) {
        recordFailure(error, now, 0L);
    }

    /**
     * Échec d'envoi transitoire : backoff exponentiel {@code min(2^tentatives × 5 s, 1 h)} plus une gigue
     * (en secondes) qui évite que toutes les instances relancent au même moment. Au-delà de
     * {@link #MAX_ATTEMPTS} essais : DEAD.
     */
    public void recordFailure(String error, Instant now, long jitterSeconds) {
        if (isFinal()) {
            throw new DomainException("Événement déjà finalisé : " + status);
        }
        attempts++;
        lastError = truncate(error);
        if (attempts >= MAX_ATTEMPTS) {
            status = OutboxStatus.DEAD;
            return;
        }
        status = OutboxStatus.FAILED;
        nextAttemptAt = now.plusSeconds(backoffSeconds(attempts) + Math.max(0L, jitterSeconds));
    }

    /** Délai avant le prochain essai après {@code attempts} échecs (plafonné à une heure). */
    public static long backoffSeconds(int attempts) {
        return Math.min(3600L, (1L << Math.min(attempts, 20)) * 5L);
    }
}
