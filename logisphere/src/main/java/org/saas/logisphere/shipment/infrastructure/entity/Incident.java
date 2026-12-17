package org.saas.logisphere.shipment.infrastructure.entity;

import org.saas.logisphere.shipment.dto.IncidentStatus;
import org.saas.logisphere.shipment.dto.IncidentType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.LifecycleStatus;
import org.saas.logisphere.shared.domain.TenantOwned;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Incident opérationnel (perte, dommage, panne...) signalé par un employé du tenant. */
@Entity
@Table(name = "incident", schema = "shipment")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Incident extends AuditableEntity implements TenantOwned {

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "shipment_id", updatable = false)
    private UUID shipmentId;

    @Column(name = "parcel_id", updatable = false)
    private UUID parcelId;

    @Column(name = "mission_id", updatable = false)
    private UUID missionId;

    @Column(name = "vehicle_id", updatable = false)
    private UUID vehicleId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20, updatable = false)
    private IncidentType type;

    @Column(name = "description")
    private String description;

    /** Clés de stockage des preuves, liste JSON. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "evidence_urls", columnDefinition = "jsonb")
    private String evidenceUrls;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private IncidentStatus status;

    @Column(name = "reported_by", nullable = false, updatable = false)
    private UUID reportedBy;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    /** Commentaire obligatoire à la résolution (US-DSP-09). */
    @Column(name = "resolution_note")
    private String resolutionNote;

    /** Date d'escalade à l'administrateur. */
    @Column(name = "escalated_at")
    private Instant escalatedAt;

    private Incident(UUID tenantId, IncidentType type, UUID shipmentId, UUID parcelId, UUID missionId,
                     UUID vehicleId, String description, String evidenceUrlsJson, UUID reportedBy) {
        super(Ids.newId());
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
        this.type = Objects.requireNonNull(type, "type");
        this.shipmentId = shipmentId;
        this.parcelId = parcelId;
        this.missionId = missionId;
        this.vehicleId = vehicleId;
        this.description = description;
        this.evidenceUrls = evidenceUrlsJson;
        this.reportedBy = Objects.requireNonNull(reportedBy, "reportedBy");
        this.status = IncidentStatus.OPEN;
    }

    public static Incident report(UUID tenantId, IncidentType type, UUID shipmentId, UUID parcelId, UUID missionId,
                                  UUID vehicleId, String description, String evidenceUrlsJson, UUID reportedByEmployeeId) {
        return new Incident(tenantId, type, shipmentId, parcelId, missionId, vehicleId, description,
                evidenceUrlsJson, reportedByEmployeeId);
    }

    /** OPEN → ESCALATED : l'incident remonte à l'administrateur (409 si déjà résolu). */
    public void escalate(Instant at) {
        status = LifecycleStatus.transition(status, IncidentStatus.ESCALATED);
        if (escalatedAt == null) {
            escalatedAt = Objects.requireNonNull(at, "at");
        }
    }

    /** OPEN/ESCALATED → RESOLVED avec un commentaire obligatoire (422 sinon). */
    public void resolve(Instant at, String note) {
        if (note == null || note.isBlank()) {
            throw new org.saas.logisphere.shared.domain.DomainException("RESOLUTION_NOTE_REQUIRED",
                    "Un commentaire de résolution est obligatoire");
        }
        status = LifecycleStatus.transition(status, IncidentStatus.RESOLVED);
        resolvedAt = Objects.requireNonNull(at, "at");
        resolutionNote = note.trim();
    }

    /** Vrai pour une panne ou un accident de véhicule (le véhicule doit passer hors service). */
    public boolean isVehicleFailure() {
        return vehicleId != null && (type == IncidentType.BREAKDOWN || type == IncidentType.ACCIDENT);
    }
}
