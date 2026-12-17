package org.saas.logisphere.fleet.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.saas.logisphere.fleet.dto.VehicleStatus;
import org.saas.logisphere.fleet.dto.VehicleType;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.LifecycleStatus;
import org.saas.logisphere.shared.domain.TenantOwned;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Véhicule d'un transporteur (donnée privée du tenant).
 * <ul>
 *   <li>Immatriculation unique par tenant (normalisée en majuscules, sans espaces superflus).</li>
 *   <li>Cycle de vie (spéc. 09 §2) : AVAILABLE ↔ IN_USE, MAINTENANCE, OUT_OF_SERVICE ; transitions vérifiées.</li>
 *   <li>RG-FLT-01 : un véhicule en MAINTENANCE / OUT_OF_SERVICE, ou dont l'assurance ou le contrôle technique
 *   est expiré, ne peut recevoir aucune affectation.</li>
 *   <li>RG-FLT-03 : jamais supprimé, archivé (OUT_OF_SERVICE + {@code archivedAt}).</li>
 *   <li>RG-FLT-04 : verrou optimiste ({@code version}).</li>
 * </ul>
 */


@Entity
@Table(name = "vehicle", schema = "fleet",
        uniqueConstraints = @UniqueConstraint(name = "uq_vehicle_tenant_plate", columnNames = {"tenant_id", "plate_number"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Vehicle extends AuditableEntity implements TenantOwned {

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    /** Agence de rattachement (module carrier) ; simple UUID, l'appartenance au tenant est vérifiée par le service. */
    @Column(name = "agency_id")
    private UUID agencyId;

    @Column(name = "plate_number", nullable = false, length = 20)
    private String plateNumber;

    @Column(name = "label", length = 100)
    private String label;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private VehicleType type;

    @Column(name = "max_weight_kg", nullable = false, precision = 10, scale = 2)
    private BigDecimal maxWeightKg;

    @Column(name = "max_volume_m3", nullable = false, precision = 10, scale = 2)
    private BigDecimal maxVolumeM3;

    /** Équipements, liste JSON (ex. ["TAIL_LIFT","REFRIGERATED"]). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "equipment", columnDefinition = "jsonb")
    private String equipment;

    @Column(name = "insurance_expiry")
    private LocalDate insuranceExpiry;

    @Column(name = "inspection_expiry")
    private LocalDate inspectionExpiry;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private VehicleStatus status;

    @Column(name = "archived_at")
    private Instant archivedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    private Vehicle(UUID tenantId, String plateNumber, VehicleType type, BigDecimal maxWeightKg,
                    BigDecimal maxVolumeM3, UUID agencyId) {
        super(Ids.newId());
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
        this.plateNumber = normalizePlate(plateNumber);
        this.type = Objects.requireNonNull(type, "type");
        changeCapacity(maxWeightKg, maxVolumeM3);
        this.agencyId = agencyId;
        this.status = VehicleStatus.AVAILABLE;
    }

    /** Enregistre un nouveau véhicule, disponible (US-FLT-01). */
    public static Vehicle register(UUID tenantId, String plateNumber, VehicleType type, BigDecimal maxWeightKg,
                                   BigDecimal maxVolumeM3, UUID agencyId) {
        return new Vehicle(tenantId, plateNumber, type, maxWeightKg, maxVolumeM3, agencyId);
    }

    /** Normalise l'immatriculation : majuscules, espaces internes réduits. Utilisé aussi pour la recherche de doublon. */
    public static String normalizePlate(String plate) {
        String value = Objects.requireNonNull(plate, "plateNumber").trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
        if (value.isEmpty() || value.length() > 20) {
            throw new DomainException("Immatriculation invalide");
        }
        return value;
    }

    // ---------------------------------------------------------------- Modifications du dossier

    public void describe(String label, String equipmentJson, UUID agencyId) {
        requireNotArchived();
        this.label = label == null || label.isBlank() ? null : label.trim();
        this.equipment = equipmentJson;
        this.agencyId = agencyId;
    }

    public void changeCapacity(BigDecimal maxWeightKg, BigDecimal maxVolumeM3) {
        Objects.requireNonNull(maxWeightKg, "maxWeightKg");
        Objects.requireNonNull(maxVolumeM3, "maxVolumeM3");
        if (maxWeightKg.signum() <= 0 || maxVolumeM3.signum() <= 0) {
            throw new DomainException("Capacité de véhicule non positive");
        }
        this.maxWeightKg = maxWeightKg;
        this.maxVolumeM3 = maxVolumeM3;
    }

    /** Dates d'expiration des documents (assurance, visite technique) : base des alertes J-30 / J-7. */
    public void updateDocuments(LocalDate insuranceExpiry, LocalDate inspectionExpiry) {
        requireNotArchived();
        this.insuranceExpiry = insuranceExpiry;
        this.inspectionExpiry = inspectionExpiry;
    }

    // ---------------------------------------------------------------- Cycle de vie

    /** Entretien planifié : le véhicule n'est plus proposé au dispatcher (US-FLT-02). */
    public void sendToMaintenance() {
        requireNotArchived();
        status = LifecycleStatus.transition(status, VehicleStatus.MAINTENANCE);
    }

    /** Panne, accident ou document expiré : hors service. */
    public void putOutOfService() {
        requireNotArchived();
        status = LifecycleStatus.transition(status, VehicleStatus.OUT_OF_SERVICE);
    }

    /**
     * Remise en service (fin d'entretien, réparation). Refusée si un document est expiré à la date donnée :
     * sinon le traitement quotidien le remettrait aussitôt hors service.
     */
    public void returnToService(LocalDate today) {
        requireNotArchived();
        if (hasExpiredDocumentOn(today)) {
            throw new DomainException("VEHICLE_DOCUMENT_EXPIRED",
                    "Assurance ou contrôle technique expiré : renouvelez le document avant la remise en service");
        }
        status = LifecycleStatus.transition(status, VehicleStatus.AVAILABLE);
    }

    /** Début de service d'un chauffeur avec ce véhicule. */
    public void markInUse() {
        requireNotArchived();
        status = LifecycleStatus.transition(status, VehicleStatus.IN_USE);
    }

    /** Fin de service : le véhicule redevient disponible s'il était en service (sinon inchangé). */
    public void release() {
        if (status == VehicleStatus.IN_USE) {
            status = VehicleStatus.AVAILABLE;
        }
    }

    /** Archivage (RG-FLT-03) : le véhicule passe hors service et disparaît des listes actives. */
    public void archive(Instant at) {
        if (archivedAt != null) {
            return; // idempotent
        }
        if (status == VehicleStatus.IN_USE) {
            throw new ConflictException("Le véhicule est en service : terminez le service avant de l'archiver");
        }
        status = LifecycleStatus.transition(status, VehicleStatus.OUT_OF_SERVICE);
        archivedAt = Objects.requireNonNull(at, "at");
    }

    // ---------------------------------------------------------------- Règles de lecture

    public boolean isArchived() {
        return archivedAt != null;
    }

    public boolean hasExpiredDocumentOn(LocalDate day) {
        return (insuranceExpiry != null && insuranceExpiry.isBefore(day))
                || (inspectionExpiry != null && inspectionExpiry.isBefore(day));
    }

    /** RG-FLT-01 : affectable à une mission de ce jour (disponible ou déjà en service, documents valides). */
    public boolean isOperationalOn(LocalDate day) {
        return !isArchived()
                && (status == VehicleStatus.AVAILABLE || status == VehicleStatus.IN_USE)
                && !hasExpiredDocumentOn(day);
    }

    /** Ancienne règle conservée : strictement disponible et documents valides. */
    public boolean isAssignableOn(LocalDate day) {
        return status == VehicleStatus.AVAILABLE && isOperationalOn(day);
    }

    public boolean canCarry(BigDecimal weightKg, BigDecimal volumeM3) {
        return weightKg.compareTo(maxWeightKg) <= 0 && (volumeM3 == null || volumeM3.compareTo(maxVolumeM3) <= 0);
    }

    private void requireNotArchived() {
        if (archivedAt != null) {
            throw new ConflictException("Véhicule archivé : aucune modification possible");
        }
    }

}
