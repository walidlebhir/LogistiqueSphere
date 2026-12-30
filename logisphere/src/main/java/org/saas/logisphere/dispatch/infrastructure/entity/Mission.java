package org.saas.logisphere.dispatch.infrastructure.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UpdateTimestamp;
import org.saas.logisphere.dispatch.dto.AssignmentStatus;
import org.saas.logisphere.dispatch.dto.MissionStatus;
import org.saas.logisphere.dispatch.dto.MissionType;
import org.saas.logisphere.shared.domain.BaseEntity;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.LifecycleStatus;
import org.saas.logisphere.shared.domain.TenantOwned;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Mission (collecte, transfert, livraison, retour) — agrégat du module dispatch.
 * <p>
 * Cycle de vie (règles transverses §3.3) : PLANNED → ASSIGNED → IN_PROGRESS → COMPLETED, ou FAILED / CANCELLED.
 * <ul>
 *   <li>RG-DSP-01 : la mission ne passe ASSIGNED qu'avec une affectation ACCEPTED ; une proposition la laisse PLANNED.</li>
 *   <li>US-DSP-04 CA4 : une réaffectation révoque l'affectation active précédente (historique conservé).</li>
 *   <li>US-DSP-05 : un refus du chauffeur ramène la mission en PLANNED.</li>
 *   <li>US-DSP-10 : annulation avec motif obligatoire ; l'affectation active est révoquée.</li>
 *   <li>Au plus une affectation active (index unique partiel en base) ; les chevauchements entre missions d'un
 *   même chauffeur / véhicule sont contrôlés par le service ({@code MissionRepository.findActiveAssignmentsOnDay}).</li>
 * </ul>
 */
@Entity
@Table(name = "mission", schema = "dispatch")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Mission extends BaseEntity implements TenantOwned {

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "transport_leg_id", updatable = false)
    private UUID transportLegId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 15, updatable = false)
    private MissionType type;

    /** Agence de rattachement : périmètre du dispatcher (RG-DSP-06). */
    @Column(name = "agency_id")
    private UUID agencyId;

    @Column(name = "label", length = 200)
    private String label;

    @Column(name = "scheduled_date", nullable = false)
    private LocalDate scheduledDate;

    @Column(name = "window_start")
    private Instant windowStart;

    @Column(name = "window_end")
    private Instant windowEnd;

    @Column(name = "route_order")
    private Integer routeOrder;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private MissionStatus status;

    @Column(name = "delivery_departed_at")
    private Instant deliveryDepartedAt;

    public void recordDeliveryDeparture(Instant at) {
        if (type != MissionType.DELIVERY || status != MissionStatus.IN_PROGRESS || deliveryDepartedAt != null
                || parcels.size() != 1 || parcels.stream().anyMatch(p -> p.scannedAt() == null || at.isBefore(p.scannedAt()))) {
            throw new org.saas.logisphere.shared.domain.ConflictException("DELIVERY_DEPARTURE_INVALID", "Depart non autorise");
        }
        deliveryDepartedAt = at;
    }

    @Column(name = "retry_of_mission_id", updatable = false)
    private UUID retryOfMissionId;

    public void linkDeliveryRetry(UUID failedMissionId) {
        if (type != MissionType.DELIVERY || status != MissionStatus.PLANNED || retryOfMissionId != null)
            throw new org.saas.logisphere.shared.domain.ConflictException("DELIVERY_RETRY_INVALID", "Nouvelle mission requise");
        retryOfMissionId = Objects.requireNonNull(failedMissionId);
    }

    @Column(name = "delivery_failed_at")
    private Instant deliveryFailedAt;

    @Column(name = "delivery_failure_comment", length = 500)
    private String deliveryFailureComment;

    @Column(name = "delivery_failure_photo_id")
    private UUID deliveryFailurePhotoId;

    public void recordDeliveryFailure(Instant at, String comment, UUID photoId) {
        if (type != MissionType.DELIVERY || status != MissionStatus.IN_PROGRESS || deliveryDepartedAt == null
                || at.isBefore(deliveryDepartedAt) || deliveryFailedAt != null)
            throw new org.saas.logisphere.shared.domain.ConflictException("DELIVERY_FAILURE_INVALID", "Echec de livraison non autorise");
        deliveryFailedAt = at;
        deliveryFailureComment = comment;
        deliveryFailurePhotoId = photoId;
    }

    @Column(name = "failure_reason", length = 50)
    private String failureReason;

    @Column(name = "cancel_reason", length = 200)
    private String cancelReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Getter(AccessLevel.NONE)
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "mission_parcel", schema = "dispatch", joinColumns = @JoinColumn(name = "mission_id"))
    private Set<MissionParcel> parcels = new HashSet<>();

    @Getter(AccessLevel.NONE)
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @JoinColumn(name = "mission_id", nullable = false, updatable = false)
    @OrderBy("assignedAt ASC")
    private List<DriverAssignment> assignments = new ArrayList<>();

    private Mission(UUID tenantId, MissionType type, UUID transportLegId, LocalDate scheduledDate, Instant now) {
        super(Ids.newId());
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
        this.type = Objects.requireNonNull(type, "type");
        this.transportLegId = transportLegId;
        this.scheduledDate = Objects.requireNonNull(scheduledDate, "scheduledDate");
        this.createdAt = Objects.requireNonNull(now, "now");
        this.status = MissionStatus.PLANNED;
    }

    /** Crée une mission planifiée (US-DSP-02). */
    public static Mission plan(UUID tenantId, MissionType type, UUID transportLegId, LocalDate scheduledDate,
                               Instant now) {
        return new Mission(tenantId, type, transportLegId, scheduledDate, now);
    }

    /** Libellé et agence de rattachement (modifiables tant que la mission n'a pas démarré). */
    public void describe(String label, UUID agencyId) {
        requireModifiable();
        this.label = label == null || label.isBlank() ? null : label.trim();
        this.agencyId = agencyId;
    }

    public void addParcel(UUID parcelId) {
        requireModifiable();
        if (parcels.stream().noneMatch(p -> p.parcelId().equals(parcelId))) {
            parcels.add(new MissionParcel(parcelId, null));
        }
    }

    /** Scan d'un colis de la mission ; un scan rejoué conserve la première heure. */
    public void scanParcel(UUID parcelId, Instant at) {
        MissionParcel parcel = parcels.stream().filter(p -> p.parcelId().equals(parcelId)).findFirst()
                .orElseThrow(() -> new DomainException("Colis hors mission : " + parcelId));
        if (parcel.scannedAt() == null) {
            parcels.remove(parcel);
            parcels.add(new MissionParcel(parcelId, at));
        }
    }

    /** Replanifie : date, ordre dans la tournée (US-DSP-03) et créneau. */
    public void reschedule(LocalDate date, Integer routeOrder) {
        reschedule(date, routeOrder, windowStart, windowEnd);
    }

    public void reschedule(LocalDate date, Integer routeOrder, Instant windowStart, Instant windowEnd) {
        requireModifiable();
        if (windowStart != null && windowEnd != null && !windowEnd.isAfter(windowStart)) {
            throw new DomainException("INVALID_TIME_WINDOW", "La fin du créneau doit être après son début");
        }
        if (routeOrder != null && routeOrder < 0) {
            throw new DomainException("INVALID_ROUTE_ORDER", "L'ordre dans la tournée doit être positif");
        }
        this.scheduledDate = Objects.requireNonNull(date, "date");
        this.routeOrder = routeOrder;
        this.windowStart = windowStart;
        this.windowEnd = windowEnd;
    }

    /**
     * Propose la mission à un chauffeur (+ véhicule). L'affectation active précédente est révoquée.
     * La mission reste (ou revient) PLANNED jusqu'à l'acceptation (RG-DSP-01).
     */
    public DriverAssignment assign(UUID driverId, UUID vehicleId, UUID assignedByEmployeeId, Instant at) {
        revokeActiveAssignment();
        DriverAssignment assignment = new DriverAssignment(driverId, vehicleId, assignedByEmployeeId, at);
        assignments.add(assignment);
        return assignment;
    }

    /** Relinquish the active assignment before persisting the replacement in the same transaction. */
    public void revokeActiveAssignment() {
        requireModifiable();
        activeAssignment().ifPresent(DriverAssignment::revoke);
        if (status == MissionStatus.ASSIGNED) {
            status = LifecycleStatus.transition(status, MissionStatus.PLANNED);
        }
    }

    /** Le chauffeur accepte (ou acceptation directe si le tenant ne l'exige pas) : mission ASSIGNED. */
    public void acceptAssignment(UUID driverId) {
        acceptAssignment(driverId, null);
    }

    public void acceptAssignment(UUID driverId, Instant at) {
        DriverAssignment active = requireActiveAssignmentOf(driverId);
        if (active.getStatus() == AssignmentStatus.ACCEPTED) {
            return; // acceptation rejouée (app hors connexion) : idempotente
        }
        active.accept(at);
        status = LifecycleStatus.transition(status, MissionStatus.ASSIGNED);
    }

    /** Refus du chauffeur : la mission revient en planification (US-DSP-05). */
    public void declineAssignment(UUID driverId) {
        declineAssignment(driverId, null, null);
    }

    public void declineAssignment(UUID driverId, Instant at, String reason) {
        DriverAssignment active = requireActiveAssignmentOf(driverId);
        if (active.getStatus() != AssignmentStatus.PROPOSED) {
            throw new DomainException("ASSIGNMENT_ALREADY_ACCEPTED",
                    "Affectation déjà acceptée : demandez une réaffectation au dispatcher");
        }
        active.decline(at, reason);
        status = LifecycleStatus.transition(status, MissionStatus.PLANNED);
    }

    /** Démarrage par le chauffeur affecté, dont l'affectation est acceptée. */
    public void start(UUID driverId) {
        DriverAssignment active = requireActiveAssignmentOf(driverId);
        if (active.getStatus() != AssignmentStatus.ACCEPTED) {
            throw new DomainException("ASSIGNMENT_NOT_ACCEPTED", "Affectation non acceptée");
        }
        status = LifecycleStatus.transition(status, MissionStatus.IN_PROGRESS);
    }

    public void complete() {
        status = LifecycleStatus.transition(status, MissionStatus.COMPLETED);
    }

    /** Échec motivé (motif normalisé, ex. ABSENT, WRONG_ADDRESS). */
    public void fail(String normalizedReason) {
        status = LifecycleStatus.transition(status, MissionStatus.FAILED);
        failureReason = Objects.requireNonNull(normalizedReason, "reason");
    }

    /** Annulation sans motif (conservée pour compatibilité) : préférer {@link #cancel(String)}. */
    public void cancel() {
        cancel("CANCELLED");
    }

    /** Annulation avec motif obligatoire (US-DSP-10) : libère l'affectation active. */
    public void cancel(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new DomainException("REASON_REQUIRED", "Le motif d'annulation est obligatoire");
        }
        status = LifecycleStatus.transition(status, MissionStatus.CANCELLED);
        cancelReason = reason.trim();
        activeAssignment().ifPresent(DriverAssignment::revoke);
    }

    public Optional<DriverAssignment> activeAssignment() {
        return assignments.stream().filter(a -> a.getStatus().isActive()).findFirst();
    }

    /** Vrai si les créneaux se chevauchent ; un créneau absent est considéré comme « toute la journée ». */
    public boolean overlaps(Mission other) {
        if (!scheduledDate.equals(other.scheduledDate)) {
            return false;
        }
        if (windowStart == null || windowEnd == null || other.windowStart == null || other.windowEnd == null) {
            return true;
        }
        return windowStart.isBefore(other.windowEnd) && other.windowStart.isBefore(windowEnd);
    }

    public Set<MissionParcel> getParcels() {
        return Collections.unmodifiableSet(parcels);
    }

    public List<DriverAssignment> getAssignments() {
        return Collections.unmodifiableList(assignments);
    }

    private DriverAssignment requireActiveAssignmentOf(UUID driverId) {
        return activeAssignment().filter(a -> a.getDriverId().equals(driverId))
                .orElseThrow(() -> new DomainException("NOT_ASSIGNED_TO_DRIVER", "Mission non affectée à ce chauffeur"));
    }

    private void requireModifiable() {
        if (status != MissionStatus.PLANNED && status != MissionStatus.ASSIGNED) {
            throw new DomainException("MISSION_NOT_MODIFIABLE", "Mission non modifiable dans l'état " + status);
        }
    }
}
