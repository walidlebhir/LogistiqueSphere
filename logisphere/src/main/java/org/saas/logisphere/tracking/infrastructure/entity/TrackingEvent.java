package org.saas.logisphere.tracking.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import jakarta.persistence.Embedded;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.saas.logisphere.shared.domain.BaseEntity;
import org.saas.logisphere.shared.domain.GeoPoint;
import org.saas.logisphere.shared.domain.Ids;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Événement de suivi, en ajout seul (aucune modification). Dédupliqué par {@code idempotencyKey} :
 * un scan hors connexion rejoué ne crée pas de doublon. {@code occurredAt} est l'heure terrain,
 * {@code receivedAt} l'heure serveur.
 */
@Entity
@Table(name = "tracking_event", schema = "tracking")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TrackingEvent extends BaseEntity {

    @Column(name = "shipment_id", nullable = false, updatable = false)
    private UUID shipmentId;

    @Column(name = "parcel_id", updatable = false)
    private UUID parcelId;

    @Column(name = "transport_leg_id", updatable = false)
    private UUID transportLegId;

    @Column(name = "mission_id", updatable = false)
    private UUID missionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 30, updatable = false)
    private TrackingEventType eventType;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "received_at", nullable = false, updatable = false)
    private Instant receivedAt;

    @Embedded
    private GeoPoint location;

    @Column(name = "actor_employee_id", updatable = false)
    private UUID actorEmployeeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 15, updatable = false)
    private EventSource source;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 100, updatable = false)
    private String idempotencyKey;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", columnDefinition = "jsonb", updatable = false)
    private String payload;

    private TrackingEvent(Record r, Instant receivedAt) {
        super(Ids.newId());
        this.shipmentId = Objects.requireNonNull(r.shipmentId(), "shipmentId");
        this.parcelId = r.parcelId();
        this.transportLegId = r.transportLegId();
        this.missionId = r.missionId();
        this.eventType = Objects.requireNonNull(r.eventType(), "eventType");
        this.occurredAt = Objects.requireNonNull(r.occurredAt(), "occurredAt");
        this.receivedAt = Objects.requireNonNull(receivedAt, "receivedAt");
        this.location = r.location();
        this.actorEmployeeId = r.actorEmployeeId();
        this.source = Objects.requireNonNull(r.source(), "source");
        this.idempotencyKey = Objects.requireNonNull(r.idempotencyKey(), "idempotencyKey");
        this.payload = r.payloadJson();
    }

    public static TrackingEvent record(Record record, Instant receivedAt) {
        return new TrackingEvent(record, receivedAt);
    }

    /** Données d'un événement reçu du terrain ou d'un partenaire. */
    public record Record(UUID shipmentId, UUID parcelId, UUID transportLegId, UUID missionId,
                         TrackingEventType eventType, Instant occurredAt, GeoPoint location, UUID actorEmployeeId,
                         EventSource source, String idempotencyKey, String payloadJson) {
    }
}
