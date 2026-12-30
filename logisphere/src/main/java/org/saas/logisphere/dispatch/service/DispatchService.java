package org.saas.logisphere.dispatch.service;

import org.saas.logisphere.carrier.service.CarrierService;
import org.saas.logisphere.dispatch.dto.AssignMissionRequest;
import org.saas.logisphere.dispatch.dto.AssignmentDeclined;
import org.saas.logisphere.dispatch.dto.AssignmentView;
import org.saas.logisphere.dispatch.dto.CreateMissionRequest;
import org.saas.logisphere.dispatch.dto.DriverAssigned;
import org.saas.logisphere.dispatch.dto.MissionCancelled;
import org.saas.logisphere.dispatch.dto.MissionCompleted;
import org.saas.logisphere.dispatch.dto.MissionPlanned;
import org.saas.logisphere.dispatch.dto.MissionStatus;
import org.saas.logisphere.dispatch.dto.MissionType;
import org.saas.logisphere.dispatch.dto.MissionView;
import org.saas.logisphere.dispatch.dto.OperationsOverview;
import org.saas.logisphere.dispatch.dto.RescheduleMissionRequest;
import org.saas.logisphere.dispatch.infrastructure.entity.DriverAssignment;
import org.saas.logisphere.dispatch.infrastructure.entity.Mission;
import org.saas.logisphere.dispatch.infrastructure.repository.MissionRepository;
import org.saas.logisphere.driver.dto.DriverSnapshot;
import org.saas.logisphere.driver.service.DriverService;
import org.saas.logisphere.fleet.dto.DocumentAlert;
import org.saas.logisphere.fleet.dto.VehicleSnapshot;
import org.saas.logisphere.fleet.service.FleetService;
import org.saas.logisphere.shared.domain.AuditRecord;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.NotFoundException;
import org.saas.logisphere.shared.web.PageResponse;
import org.saas.logisphere.shipment.service.IncidentService;
import org.saas.logisphere.shipment.service.ShipmentService;
import org.saas.logisphere.shipment.dto.PickupAssignmentRequirements;
import org.saas.logisphere.driver.dto.DriverAvailability;
import org.saas.logisphere.fleet.dto.VehicleStatus;
import org.saas.logisphere.tenant.dto.EmployeeView;
import org.saas.logisphere.dispatch.dto.PickupDriverNotification;
import org.saas.logisphere.tenant.dto.EmployeeRole;
import org.saas.logisphere.tenant.dto.TenantMembership;
import org.saas.logisphere.tenant.service.TenantService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Planification et exécution des missions (spéc. 06 dispatcher, 08 chauffeur).
 * <p>
 * Droits (matrice spéc. 04) :
 * <ul>
 *   <li>missions, tournées, affectations : écriture ADMIN et DISPATCHER ; lecture FLEET_MANAGER ;</li>
 *   <li>RG-DSP-06 : un DISPATCHER rattaché à une agence ne voit et ne modifie que les missions de son agence
 *   (une mission hors périmètre est « introuvable », 404) ;</li>
 *   <li>RG-DRV-01 : le chauffeur ne voit et n'agit que sur les missions dont il a l'affectation active.</li>
 * </ul>
 * Contrôles bloquants à l'affectation (US-DSP-04 CA2) : permis valide le jour de la mission, catégorie compatible
 * avec le véhicule (RG-FLT-02), véhicule affectable (RG-FLT-01), pas de chevauchement avec une autre affectation
 * active du chauffeur ou du véhicule (RG-DSP-02). Le chauffeur est verrouillé ({@code SELECT … FOR UPDATE})
 * pendant le contrôle : deux affectations simultanées du même chauffeur ne peuvent pas réussir toutes les deux.
 */
@Service
@Transactional(readOnly = true)
public class DispatchService {

    private static final EmployeeRole[] PLANNERS = {EmployeeRole.DISPATCHER};
    private static final EmployeeRole[] READERS = {EmployeeRole.DISPATCHER, EmployeeRole.FLEET_MANAGER};
    private static final LocalDate MIN_DATE = LocalDate.of(2000, 1, 1);
    private static final LocalDate MAX_DATE = LocalDate.of(9999, 12, 31);

    private final MissionRepository missions;
    private final TenantService tenants;
    private final CarrierService carriers;
    private final FleetService fleet;
    private final DriverService drivers;
    private final IncidentService incidents;
    private final ShipmentService shipments;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    DispatchService(MissionRepository missions, TenantService tenants, CarrierService carriers, FleetService fleet,
                    DriverService drivers, IncidentService incidents, ShipmentService shipments, ApplicationEventPublisher events, Clock clock) {
        this.missions = missions;
        this.tenants = tenants;
        this.carriers = carriers;
        this.fleet = fleet;
        this.drivers = drivers;
        this.incidents = incidents;
        this.shipments = shipments;
        this.events = events;
        this.clock = clock;
    }

    // ================================================================ Dispatcher (Business)

    public void authorizePickupProofReader(UUID userId, UUID tenantId, UUID missionId) {
        TenantMembership me = tenants.requireMembership(tenantId, userId, PLANNERS);
        Mission mission = requireMission(me, missionId);
        if (!isLinkedPickup(mission)) throw new NotFoundException("Collecte introuvable");
    }

    /** Liste paginée des missions d'une période (défaut : aujourd'hui). Rôles : ADMIN, DISPATCHER, FLEET_MANAGER. */
    public PageResponse<MissionView> list(UUID userId, UUID tenantId, LocalDate from, LocalDate to,
                                          MissionStatus status, MissionType type, UUID agencyId, int page, int size) {
        TenantMembership me = tenants.requireMembership(tenantId, userId, READERS);
        UUID scope = scopeOf(me);
        if (scope != null && agencyId != null && !scope.equals(agencyId)) {
            return new PageResponse<>(List.of(), Math.max(page, 0), PageResponse.clampSize(size), 0, 0);
        }
        LocalDate start = from != null ? from : (to != null ? MIN_DATE : today());
        LocalDate end = to != null ? to : (from != null ? MAX_DATE : today());
        var result = missions.search(tenantId, start, end, status, type, scope != null ? scope : agencyId,
                PageRequest.of(Math.max(page, 0), PageResponse.clampSize(size)));
        Map<UUID, String> names = driverNames(tenantId, result.getContent());
        Map<UUID, String> plates = vehiclePlates(tenantId, result.getContent());
        return PageResponse.of(result, m -> view(m, names, plates, false));
    }

    public PageResponse<org.saas.logisphere.shipment.dto.ShipmentOperationsSummary> operationsShipments(
            UUID userId, UUID tenantId, String tracking, int page, int size) {
        var me = tenants.requireMembership(tenantId, userId, PLANNERS);
        return shipments.operations(tenantId, scopeOf(me), tracking, page, size);
    }

    public org.saas.logisphere.dispatch.dto.ShipmentOperationsContext shipmentOperations(
            UUID userId, UUID tenantId, UUID shipmentId) {
        var me = tenants.requireMembership(tenantId, userId, PLANNERS);
        var scope = scopeOf(me);
        var shipment = shipments.operationsDetail(tenantId, scope, shipmentId);
        var parcelIds = shipment.parcels().stream().map(p -> p.id()).toList();
        var legIds = shipment.segments().stream().map(l -> l.id()).toList();
        var list = missions.findShipmentMissions(tenantId, scope, parcelIds, legIds);
        var names = driverNames(tenantId, list);
        var plates = vehiclePlates(tenantId, list);
        var details = list.stream().map(m -> view(m, names, plates, true)).toList();
        Map<UUID, org.saas.logisphere.dispatch.dto.ShipmentOperationsContext.FailureEvidence> failures = new HashMap<>();
        list.stream().filter(m -> m.getDeliveryFailedAt() != null).forEach(m -> failures.put(m.getId(),
                new org.saas.logisphere.dispatch.dto.ShipmentOperationsContext.FailureEvidence(
                        m.getDeliveryFailureComment(), m.getDeliveryFailurePhotoId())));
        return new org.saas.logisphere.dispatch.dto.ShipmentOperationsContext(shipment, details, failures, scope != null);
    }

    public Map<UUID, String> historyActorNames(UUID userId, UUID tenantId, Collection<UUID> actorIds) {
        tenants.requireMembership(tenantId, userId, PLANNERS);
        return tenants.findEmployees(tenantId, actorIds).stream().collect(Collectors.toMap(EmployeeView::id,
                e -> (Objects.toString(e.firstName(), "") + " " + Objects.toString(e.lastName(), "")).trim()));
    }

    /** Détail d'une mission avec l'historique des affectations. */
    public MissionView get(UUID userId, UUID tenantId, UUID missionId) {
        TenantMembership me = tenants.requireMembership(tenantId, userId, READERS);
        return detail(requireMission(me, missionId));
    }

    /** Crée une mission PLANNED (US-DSP-02). Rôles : ADMIN, DISPATCHER. */
    @Transactional
    public MissionView create(UUID userId, UUID tenantId, CreateMissionRequest request) {
        TenantMembership me = tenants.requireMembership(tenantId, userId, PLANNERS);
        UUID agencyId = scopeOf(me) != null ? scopeOf(me) : request.agencyId();
        requireAgency(tenantId, agencyId);
        Mission mission = Mission.plan(tenantId, request.type(), request.transportLegId(), request.scheduledDate(),
                clock.instant());
        mission.describe(request.label(), agencyId);
        mission.reschedule(request.scheduledDate(), request.routeOrder(), request.windowStart(), request.windowEnd());
        missions.save(mission);
        events.publishEvent(new MissionPlanned(mission.getId(), tenantId, mission.getType(), mission.getScheduledDate(),
                clock.instant()));
        events.publishEvent(AuditRecord.of(tenantId, userId, "MISSION_CREATED", "MISSION", mission.getId()));
        return detail(mission);
    }

    /** Appelé exclusivement par PickupPlanningService sous verrou de l'expédition. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    MissionView createLinkedPickup(UUID userId, UUID tenantId,
            org.saas.logisphere.shipment.dto.LinkedPickup linked, org.saas.logisphere.dispatch.dto.PlanPickupRequest request) {
        if (missions.activePickupParcelIds(tenantId).contains(linked.parcelId())) {
            throw new ConflictException("PICKUP_ALREADY_PLANNED", "Une mission de collecte est déjà active");
        }
        Mission mission = Mission.plan(tenantId, MissionType.PICKUP, linked.legId(), request.scheduledDate(), clock.instant());
        mission.describe(linked.trackingNumber(), linked.agencyId());
        mission.addParcel(linked.parcelId());
        mission.reschedule(request.scheduledDate(), null, request.windowStart(), request.windowEnd());
        missions.saveAndFlush(mission);
        events.publishEvent(new MissionPlanned(mission.getId(), tenantId, mission.getType(), mission.getScheduledDate(), clock.instant()));
        events.publishEvent(AuditRecord.of(tenantId, userId, "MISSION_CREATED", "MISSION", mission.getId()));
        return detail(mission);
    }

    /** Plan a nominal direct delivery from a completed, actually scanned pickup, atomically proposing the same pair. */
    @Transactional
    public MissionView planDirectDelivery(UUID userId, UUID tenantId, UUID pickupMissionId,
            org.saas.logisphere.dispatch.dto.PlanPickupRequest request) {
        var me = tenants.requireMembership(tenantId, userId, PLANNERS);
        var pickup = requireMissionForUpdate(me, pickupMissionId);
        requireVersion(pickup, request.version());
        if (!isLinkedPickup(pickup) || pickup.getStatus() != MissionStatus.COMPLETED
                || pickup.getParcels().size() != 1 || pickup.getTransportLegId() == null
                || pickup.getParcels().iterator().next().scannedAt() == null) {
            throw new ConflictException("DELIVERY_NOT_PLANNABLE", "Collecte non confirmee");
        }
        var source = pickup.activeAssignment().orElseThrow(() -> new ConflictException("DELIVERY_NOT_PLANNABLE", "Affectation de collecte introuvable"));
        if (source.getStatus() != org.saas.logisphere.dispatch.dto.AssignmentStatus.ACCEPTED) {
            throw new ConflictException("DELIVERY_NOT_PLANNABLE", "Collecte non acceptee");
        }
        UUID parcelId = pickup.getParcels().iterator().next().parcelId();
        shipments.lockCollectedDirectDelivery(tenantId, pickup.getAgencyId(), pickup.getTransportLegId(), parcelId);
        if (!carriers.lockActiveAgency(tenantId, pickup.getAgencyId())) throw new NotFoundException("Agence active introuvable");
        if (missions.activeDeliveryCount(tenantId, parcelId) > 0) {
            throw new ConflictException("DELIVERY_ALREADY_PLANNED", "Une livraison est deja active");
        }
        if (request.scheduledDate().isBefore(pickup.getScheduledDate())) {
            throw new DomainException("DELIVERY_DATE_INVALID", "Date de livraison anterieure a la collecte");
        }
        var delivery = Mission.plan(tenantId, MissionType.DELIVERY, pickup.getTransportLegId(), request.scheduledDate(), clock.instant());
        delivery.describe(pickup.getLabel(), pickup.getAgencyId());
        delivery.addParcel(parcelId);
        delivery.reschedule(request.scheduledDate(), null, request.windowStart(), request.windowEnd());
        missions.saveAndFlush(delivery);
        events.publishEvent(new MissionPlanned(delivery.getId(), tenantId, delivery.getType(), delivery.getScheduledDate(), clock.instant()));
        events.publishEvent(AuditRecord.of(tenantId, userId, "MISSION_CREATED", "MISSION", delivery.getId()));
        return assign(userId, tenantId, delivery.getId(), new AssignMissionRequest(source.getDriverId(), source.getVehicleId(), false, delivery.getVersion()));
    }

    @Transactional
    public MissionView retryDelivery(UUID userId, UUID tenantId, UUID failedMissionId,
            org.saas.logisphere.dispatch.dto.RetryDeliveryRequest request) {
        var me = tenants.requireMembership(tenantId, userId, PLANNERS);
        var failed = requireMissionForUpdate(me, failedMissionId);
        requireVersion(failed, request.version());
        if (!isLinkedDelivery(failed) || failed.getStatus() != MissionStatus.FAILED
                || failed.getDeliveryFailedAt() == null || failed.getParcels().size() != 1)
            throw new ConflictException("DELIVERY_RETRY_INVALID", "Echec de livraison confirme requis");
        UUID parcelId = failed.getParcels().iterator().next().parcelId();
        shipments.lockFailedDirectDelivery(tenantId, failed.getAgencyId(), failed.getTransportLegId(), parcelId);
        if (!carriers.lockActiveAgency(tenantId, failed.getAgencyId())) throw new NotFoundException("Agence active introuvable");
        if (missions.laterDeliveryCount(tenantId, parcelId, failed.getDeliveryDepartedAt()) > 0)
            throw new ConflictException("DELIVERY_RETRY_STALE", "Utilisez le dernier echec");
        var info = shipments.deliveryFailureInfo(tenantId, failed.getAgencyId(), failed.getTransportLegId(), parcelId);
        if (missions.executedDeliveryCount(tenantId, parcelId) >= info.maxAttempts())
            throw new ConflictException("DELIVERY_ATTEMPT_LIMIT", "Plafond atteint : decision dispatcher necessaire");
        if (missions.activeDeliveryCount(tenantId, parcelId) > 0)
            throw new ConflictException("DELIVERY_ALREADY_PLANNED", "Une livraison est deja active");
        if (request.scheduledDate().isBefore(failed.getScheduledDate()) || request.scheduledDate().isBefore(today()))
            throw new DomainException("DELIVERY_DATE_INVALID", "Date de nouvelle tentative invalide");
        var delivery = Mission.plan(tenantId, MissionType.DELIVERY, failed.getTransportLegId(), request.scheduledDate(), clock.instant());
        delivery.linkDeliveryRetry(failedMissionId);
        delivery.describe(failed.getLabel(), failed.getAgencyId());
        delivery.addParcel(parcelId);
        delivery.reschedule(request.scheduledDate(), null, request.windowStart(), request.windowEnd());
        missions.saveAndFlush(delivery);
        events.publishEvent(new MissionPlanned(delivery.getId(), tenantId, delivery.getType(), delivery.getScheduledDate(), clock.instant()));
        events.publishEvent(AuditRecord.of(tenantId, userId, "MISSION_CREATED", "MISSION", delivery.getId()));
        return assign(userId, tenantId, delivery.getId(), new AssignMissionRequest(request.driverId(), request.vehicleId(), false, delivery.getVersion()));
    }

    /**
     * Replanifie (date, ordre de tournée, créneau, libellé). Si la mission a une affectation active et que la
     * nouvelle date / le nouveau créneau crée un chevauchement, la modification est refusée (409).
     */
    @Transactional
    public MissionView reschedule(UUID userId, UUID tenantId, UUID missionId, RescheduleMissionRequest request) {
        TenantMembership me = tenants.requireMembership(tenantId, userId, PLANNERS);
        Mission mission = requireMissionForUpdate(me, missionId);
        requireVersion(mission, request.version());
        PickupAssignmentRequirements pickup = lockLinkedMission(mission);
        mission.describe(isLinkedPickup(mission) || isLinkedDelivery(mission) ? mission.getLabel() : request.label(), mission.getAgencyId());
        mission.reschedule(request.scheduledDate(), request.routeOrder(), request.windowStart(), request.windowEnd());
        Optional<DriverAssignment> active = mission.activeAssignment();
        if (active.isPresent()) {
            var driver = drivers.lockForAssignment(tenantId, active.get().getDriverId(), mission.getScheduledDate(), null).orElseThrow();
            var vehicle = fleet.lockForAssignment(tenantId, active.get().getVehicleId(), mission.getScheduledDate()).orElseThrow();
            if (pickup != null) {
                requirePickupDriver(me, driver);
                if (scopeOf(me) != null && !scopeOf(me).equals(vehicle.agencyId())) throw new NotFoundException("Vehicule hors perimetre");
                if (!vehicle.operational()) throw new DomainException("VEHICLE_NOT_ASSIGNABLE", "Vehicule indisponible");
                driver = drivers.lockForAssignment(tenantId, driver.id(), mission.getScheduledDate(), vehicle).orElseThrow();
                if (!driver.licenseValidOnDay()) throw new DomainException("LICENSE_EXPIRED", "Permis expire");
                if (!driver.canDriveVehicle()) throw new DomainException("LICENSE_CATEGORY_MISMATCH", "Categorie incompatible");
                requirePickupResources(driver, vehicle, pickup);
            }
            requireNoOverlap(tenantId, mission, active.get().getDriverId(), active.get().getVehicleId());
        }
        events.publishEvent(AuditRecord.of(tenantId, userId, "MISSION_RESCHEDULED", "MISSION", missionId));
        return detail(missions.saveAndFlush(mission));
    }

    /**
     * Affecte un chauffeur et un véhicule (US-DSP-04). Affectation PROPOSED (mission PLANNED), ou directement
     * ACCEPTED (mission ASSIGNED) si {@code directAcceptance}. Réaffectation : l'ancienne passe REVOKED.
     */
    @Transactional
    public MissionView assign(UUID userId, UUID tenantId, UUID missionId, AssignMissionRequest request) {
        TenantMembership me = tenants.requireMembership(tenantId, userId, PLANNERS);
        Mission mission = requireMissionForUpdate(me, missionId);
        requireVersion(mission, request.version());
        LocalDate day = mission.getScheduledDate();
        PickupAssignmentRequirements pickup = lockLinkedMission(mission);
        if (pickup != null && request.directAcceptance()) {
            throw new DomainException("DRIVER_ACCEPTANCE_REQUIRED", "Le chauffeur doit accepter la proposition");
        }

        if (isLinkedDelivery(mission) && mission.getRetryOfMissionId() == null && !mission.getAssignments().isEmpty()) {
            var original = mission.getAssignments().getFirst();
            if (!original.getDriverId().equals(request.driverId()) || !original.getVehicleId().equals(request.vehicleId())) {
                throw new DomainException("DELIVERY_RESOURCE_MISMATCH", "Chauffeur et vehicule de collecte requis");
            }
        }

        // 1. Chauffeur du tenant, verrouillé pour sérialiser les affectations concurrentes.
        DriverSnapshot driver = drivers.lockForAssignment(tenantId, request.driverId(), day, null)
                .orElseThrow(() -> new NotFoundException("Chauffeur introuvable : " + request.driverId()));
        EmployeeView recipient = pickup == null ? null : requirePickupDriver(me, driver);
        UUID vehicleId = request.vehicleId() != null ? request.vehicleId() : driver.currentVehicleId();
        if (vehicleId == null) {
            throw new DomainException("VEHICLE_REQUIRED", "Choisissez un véhicule (le chauffeur n'a pas de véhicule habituel)");
        }
        // 2. Véhicule du tenant, affectable le jour de la mission (RG-FLT-01).
        VehicleSnapshot vehicle = fleet.lockForAssignment(tenantId, vehicleId, day)
                .orElseThrow(() -> new NotFoundException("Véhicule introuvable : " + vehicleId));
        if (pickup != null && scopeOf(me) != null && !scopeOf(me).equals(vehicle.agencyId())) {
            throw new NotFoundException("Vehicule hors perimetre");
        }
        if (mission.getRetryOfMissionId() != null && (!Objects.equals(mission.getAgencyId(), recipient.agencyId())
                || !Objects.equals(mission.getAgencyId(), vehicle.agencyId())))
            throw new NotFoundException("Ressources hors agence de livraison");
        if (!vehicle.operational()) {
            throw new DomainException("VEHICLE_NOT_ASSIGNABLE",
                    "Véhicule en maintenance, hors service ou avec un document expiré à cette date");
        }
        // 3. Permis valide et catégorie compatible (RG-FLT-02).
        driver = drivers.lockForAssignment(tenantId, driver.id(), day, vehicle).orElseThrow();
        if (!driver.licenseValidOnDay()) {
            throw new DomainException("LICENSE_EXPIRED", "Permis du chauffeur expiré ou non renseigné à la date de la mission");
        }
        if (!driver.canDriveVehicle()) {
            throw new DomainException("LICENSE_CATEGORY_MISMATCH", "Catégorie de permis incompatible avec ce véhicule");
        }
        if (pickup != null) requirePickupResources(driver, vehicle, pickup);
        // 4. Pas de chevauchement avec une autre affectation active (RG-DSP-02).
        requireNoOverlap(tenantId, mission, driver.id(), vehicleId);

        Instant now = clock.instant();
        var previous = mission.activeAssignment().orElse(null);
        // Hibernate inserts before updates: release the partial unique index before inserting a replacement.
        if (previous != null) {
            mission.revokeActiveAssignment();
            missions.flush();
        }
        var assignment = mission.assign(driver.id(), vehicleId, me.employeeId(), now);
        if (pickup != null && previous != null && !previous.getDriverId().equals(driver.id())) {
            notifyPickupDriver(mission, previous, "PICKUP_REVOKED", now);
        }
        if (request.directAcceptance()) {
            mission.acceptAssignment(driver.id(), now);
        }
        missions.saveAndFlush(mission);

        if (recipient != null) {
            events.publishEvent(new PickupDriverNotification(tenantId, recipient.userId(), missionId,
                    assignment.getId(), isLinkedDelivery(mission) ? "DELIVERY_PROPOSED" : "PICKUP_PROPOSED", now));
        }
        String assignmentStatus = mission.activeAssignment().map(a -> a.getStatus().name()).orElseThrow();
        events.publishEvent(new DriverAssigned(missionId, tenantId, driver.id(), vehicleId, assignmentStatus, now));
        events.publishEvent(new AuditRecord(tenantId, userId, "DRIVER_ASSIGNED", "MISSION", missionId,
                Map.of("driverId", driver.id().toString(), "vehicleId", vehicleId.toString(),
                        "status", assignmentStatus)));
        return detail(mission);
    }

    /** Annule une mission avec motif obligatoire (US-DSP-10) ; l'affectation active est révoquée. */
    @Transactional
    public MissionView cancel(UUID userId, UUID tenantId, UUID missionId, String reason) {
        TenantMembership me = tenants.requireMembership(tenantId, userId, PLANNERS);
        Mission mission = requireMissionForUpdate(me, missionId);
        boolean linked = isLinkedPickup(mission);
        if (linked && mission.getStatus() == MissionStatus.CANCELLED) {
            if (reason != null && reason.trim().equals(mission.getCancelReason())) return detail(mission);
            throw new ConflictException("PICKUP_CANCEL_CONFLICT", "Collecte deja annulee");
        }
        if (linked) lockPickup(mission);
        var active = mission.activeAssignment().orElse(null);
        UUID driverId = active == null ? null : active.getDriverId();
        mission.cancel(reason);
        missions.saveAndFlush(mission);
        if (active != null && (linked || isLinkedDelivery(mission))) notifyPickupDriver(mission, active, isLinkedDelivery(mission) ? "DELIVERY_CANCELLED" : "PICKUP_CANCELLED", clock.instant());
        events.publishEvent(new MissionCancelled(missionId, tenantId, driverId, mission.getCancelReason(), clock.instant()));
        events.publishEvent(new AuditRecord(tenantId, userId, "MISSION_CANCELLED", "MISSION", missionId,
                Map.of("reason", mission.getCancelReason())));
        return detail(mission);
    }

    /** Tableau de bord des opérations du jour. Rôles : ADMIN, DISPATCHER, FLEET_MANAGER. */
    public OperationsOverview overview(UUID userId, UUID tenantId, LocalDate date) {
        TenantMembership me = tenants.requireMembership(tenantId, userId, READERS);
        LocalDate day = date != null ? date : today();
        UUID scope = scopeOf(me);
        Map<MissionStatus, Long> byStatus = new EnumMap<>(MissionStatus.class);
        for (MissionStatus s : MissionStatus.values()) {
            byStatus.put(s, 0L);
        }
        missions.countByStatusOnDay(tenantId, day, scope).forEach(c -> byStatus.put(c.getStatus(), c.getTotal()));
        List<DocumentAlert> alerts = new ArrayList<>(fleet.vehicleAlerts(tenantId, 30));
        alerts.addAll(drivers.licenseAlerts(tenantId, 30));
        alerts.sort(Comparator.comparingLong(DocumentAlert::daysLeft));
        return new OperationsOverview(day, byStatus, missions.countToPlan(tenantId, day, scope),
                fleet.summary(tenantId), drivers.summary(tenantId), incidents.countOpen(tenantId),
                alerts.stream().limit(10).toList());
    }

    // ================================================================ Chauffeur (app Driver)

    /** Mes missions sur une période (défaut : aujourd'hui), dans l'ordre de tournée (US-DRV-03). Rôle DRIVER. */
    public List<MissionView> myMissions(UUID userId, UUID tenantId, LocalDate from, LocalDate to) {
        DriverSnapshot me = requireMyDriver(userId, tenantId);
        LocalDate start = from != null ? from : today();
        LocalDate end = to != null ? to : start;
        List<Mission> list = missions.findForDriver(tenantId, me.id(), start, end);
        Map<UUID, String> plates = vehiclePlates(tenantId, list);
        Map<UUID, String> names = Map.of(me.id(), Objects.toString(me.displayName(), ""));
        return list.stream().map(m -> view(m, names, plates, false)).toList();
    }

    /** Le chauffeur accepte l'affectation : mission ASSIGNED (RG-DSP-01). */
    @Transactional
    public MissionView accept(UUID userId, UUID tenantId, UUID missionId) {
        DriverSnapshot me = requireMyDriver(userId, tenantId);
        Mission mission = requireMyMission(tenantId, me, missionId);
        if (mission.activeAssignment().orElseThrow().getStatus() == org.saas.logisphere.dispatch.dto.AssignmentStatus.ACCEPTED) {
            return detail(mission);
        }
        mission.acceptAssignment(me.id(), clock.instant());
        missions.saveAndFlush(mission);
        events.publishEvent(AuditRecord.of(tenantId, userId, "ASSIGNMENT_ACCEPTED", "MISSION", missionId));
        return detail(mission);
    }

    /** Le chauffeur refuse (motif) : la mission revient PLANNED et le dispatcher est alerté (US-DSP-05). */
    @Transactional
    public MissionView decline(UUID userId, UUID tenantId, UUID missionId, String reason) {
        DriverSnapshot me = requireMyDriver(userId, tenantId);
        Mission mission = requireMyMission(tenantId, me, missionId);
        var assignment = mission.activeAssignment().orElseThrow();
        mission.declineAssignment(me.id(), clock.instant(), reason.trim());
        missions.saveAndFlush(mission);
        if (isLinkedPickup(mission) || isLinkedDelivery(mission)) notifyPickupDispatcher(mission, assignment, isLinkedDelivery(mission) ? "DELIVERY_DECLINED" : "PICKUP_DECLINED", clock.instant());
        events.publishEvent(new AssignmentDeclined(missionId, tenantId, me.id(), reason.trim(), clock.instant()));
        events.publishEvent(new AuditRecord(tenantId, userId, "ASSIGNMENT_DECLINED", "MISSION", missionId,
                Map.of("reason", reason.trim())));
        return detail(mission);
    }

    /** Démarre la mission : le chauffeur doit être en service ; il passe ON_MISSION. */
    @Transactional
    public MissionView start(UUID userId, UUID tenantId, UUID missionId) {
        DriverSnapshot me = requireMyDriver(userId, tenantId);
        Mission mission = requireMyMission(tenantId, me, missionId);
        if (mission.getStatus() == MissionStatus.IN_PROGRESS) {
            return detail(mission); // démarrage rejoué : idempotent
        }
        mission.start(me.id());
        if (isLinkedPickup(mission) || isLinkedDelivery(mission)) {
            var requirements = lockLinkedMission(mission);
            var assignment = mission.activeAssignment().orElseThrow();
            var driver = drivers.lockForAssignment(tenantId, me.id(), today(), null).orElseThrow();
            if (driver.availability() == DriverAvailability.OFF_DUTY) {
                throw new DomainException("DRIVER_OFF_DUTY", "Commencez votre service");
            }
            if (driver.availability() != DriverAvailability.AVAILABLE) {
                throw new ConflictException("DRIVER_ON_MISSION", "Chauffeur deja en mission");
            }
            if (!Objects.equals(driver.currentVehicleId(), assignment.getVehicleId())) {
                throw new DomainException("DRIVER_WRONG_VEHICLE", "Prenez votre service avec le vehicule affecte");
            }
            var vehicle = fleet.lockForAssignment(tenantId, assignment.getVehicleId(), today()).orElseThrow();
            if (!vehicle.operational()) throw new DomainException("VEHICLE_NOT_ASSIGNABLE", "Vehicule indisponible");
            driver = drivers.lockForAssignment(tenantId, me.id(), today(), vehicle).orElseThrow();
            if (!driver.licenseValidOnDay()) throw new DomainException("LICENSE_EXPIRED", "Permis expire");
            if (!driver.canDriveVehicle()) throw new DomainException("LICENSE_CATEGORY_MISMATCH", "Categorie incompatible");
            requirePickupResources(driver, vehicle, requirements);
        }
        drivers.startMission(tenantId, me.id());
        missions.saveAndFlush(mission);
        events.publishEvent(AuditRecord.of(tenantId, userId, "MISSION_STARTED", "MISSION", missionId));
        return detail(mission);
    }

    /** Termine la mission avec succès. */
    @Transactional
    public MissionView complete(UUID userId, UUID tenantId, UUID missionId) {
        DriverSnapshot me = requireMyDriver(userId, tenantId);
        Mission mission = requireMyMission(tenantId, me, missionId);
        if (mission.getStatus() == MissionStatus.COMPLETED) {
            return detail(mission);
        }
        if (isLinkedPickup(mission)) {
            throw new ConflictException("PICKUP_CONFIRMATION_REQUIRED", "Scan et preuve de collecte obligatoires");
        }
        if (isLinkedDelivery(mission)) throw new ConflictException("DELIVERY_CONFIRMATION_REQUIRED", "Preuve de livraison obligatoire");
        mission.complete();
        finishForDriver(tenantId, me.id(), missionId);
        missions.saveAndFlush(mission);
        events.publishEvent(new MissionCompleted(missionId, tenantId, "COMPLETED", clock.instant()));
        events.publishEvent(AuditRecord.of(tenantId, userId, "MISSION_COMPLETED", "MISSION", missionId));
        return detail(mission);
    }

    /** Échec motivé (motif normalisé) ; la décision suivante revient au dispatcher (US-DRV-09). */
    @Transactional
    public MissionView fail(UUID userId, UUID tenantId, UUID missionId, String normalizedReason) {
        DriverSnapshot me = requireMyDriver(userId, tenantId);
        Mission mission = requireMyMission(tenantId, me, missionId);
        if (isLinkedPickup(mission)) {
            throw new ConflictException("PICKUP_FAILURE_COMMAND_REQUIRED", "Utilisez la declaration de collecte");
        }
        if (isLinkedDelivery(mission)) throw new ConflictException("DELIVERY_FAILURE_COMMAND_REQUIRED", "Echec de livraison non disponible");
        return failMission(userId, tenantId, mission, me.id(), normalizedReason);
    }

    /**
     * Authorizes and locks a driver's failure command; null is the existing autonomous mission path.
     * FAILED is allowed only so tracking can distinguish the original idempotent command from a new command.
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public org.saas.logisphere.dispatch.dto.PickupExecution lockPickupFailureExecution(
            UUID userId, UUID tenantId, UUID missionId) {
        var driver = requireMyDriver(userId, tenantId);
        var mission = requireMyMission(tenantId, driver, missionId);
        if (!isLinkedPickup(mission)) return null;
        if (mission.getParcels().size() != 1 || mission.getTransportLegId() == null) {
            throw new ConflictException("PICKUP_NOT_AVAILABLE", "Lien de collecte incompatible");
        }
        var assignment = mission.activeAssignment().orElseThrow();
        if (assignment.getStatus() != org.saas.logisphere.dispatch.dto.AssignmentStatus.ACCEPTED
                || (mission.getStatus() != MissionStatus.IN_PROGRESS && mission.getStatus() != MissionStatus.FAILED)
                || (mission.getStatus() == MissionStatus.IN_PROGRESS && driver.availability() != DriverAvailability.ON_MISSION)) {
            throw new ConflictException("PICKUP_NOT_IN_PROGRESS", "Collecte non demarree ou terminee");
        }
        return new org.saas.logisphere.dispatch.dto.PickupExecution(tenantId, missionId, mission.getAgencyId(),
                mission.getTransportLegId(), mission.getParcels().iterator().next().parcelId(), assignment.getId(),
                driver.employeeId(), driver.id(), mission.getStatus());
    }

    /** Tracking owns validation of the failure fact and its idempotency key in this same transaction. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public MissionView finishFailedLinkedPickup(UUID userId, UUID tenantId, UUID missionId, UUID assignmentId,
            String normalizedReason) {
        var ctx = lockPickupFailureExecution(userId, tenantId, missionId);
        if (ctx == null || !ctx.assignmentId().equals(assignmentId)) {
            throw new ConflictException("STALE_ASSIGNMENT", "Affectation modifiee");
        }
        var mission = missions.lockByIdAndTenantId(missionId, tenantId).orElseThrow();
        if (mission.getStatus() == MissionStatus.FAILED) return detail(mission);
        lockPickup(mission);
        var result = failMission(userId, tenantId, mission, ctx.driverId(), normalizedReason);
        notifyPickupDispatcher(mission, mission.activeAssignment().orElseThrow(), "PICKUP_FAILED", clock.instant());
        return result;
    }

    private MissionView failMission(UUID userId, UUID tenantId, Mission mission, UUID driverId, String normalizedReason) {
        mission.fail(normalizedReason);
        finishForDriver(tenantId, driverId, mission.getId());
        missions.saveAndFlush(mission);
        events.publishEvent(new MissionCompleted(mission.getId(), tenantId, "FAILED", clock.instant()));
        events.publishEvent(new AuditRecord(tenantId, userId, "MISSION_FAILED", "MISSION", mission.getId(),
                Map.of("reason", normalizedReason)));
        return detail(mission);
    }

    // ================================================================ Interne

    /** Agence du dispatcher (périmètre RG-DSP-06), ou {@code null} : tout le tenant. */
    private static UUID scopeOf(TenantMembership me) {
        return me.role() == EmployeeRole.DISPATCHER ? me.agencyId() : null;
    }

    private Mission requireMission(TenantMembership me, UUID missionId) {
        UUID scope = scopeOf(me);
        return missions.findByIdAndTenantId(missionId, me.tenantId())
                .filter(m -> scope == null || scope.equals(m.getAgencyId()))
                .orElseThrow(() -> new NotFoundException("Mission introuvable : " + missionId));
    }

    private Mission requireMissionForUpdate(TenantMembership me, UUID missionId) {
        UUID scope = scopeOf(me);
        return missions.lockByIdAndTenantId(missionId, me.tenantId())
                .filter(m -> scope == null || scope.equals(m.getAgencyId()))
                .orElseThrow(() -> new NotFoundException("Mission introuvable"));
    }

    private static boolean isLinkedPickup(Mission mission) {
        return mission.getType() == MissionType.PICKUP && !mission.getParcels().isEmpty();
    }

    private static boolean isLinkedDelivery(Mission mission) {
        return mission.getType() == MissionType.DELIVERY && !mission.getParcels().isEmpty();
    }

    private PickupAssignmentRequirements lockLinkedMission(Mission mission) {
        if (isLinkedPickup(mission)) return lockPickup(mission);
        if (!isLinkedDelivery(mission)) return null;
        if (mission.getParcels().size() != 1 || mission.getTransportLegId() == null)
            throw new ConflictException("DELIVERY_NOT_PLANNABLE", "Lien de livraison incompatible");
        return mission.getRetryOfMissionId() == null
                ? shipments.lockCollectedDirectDelivery(mission.getTenantId(), mission.getAgencyId(), mission.getTransportLegId(), mission.getParcels().iterator().next().parcelId())
                : shipments.lockFailedDirectDelivery(mission.getTenantId(), mission.getAgencyId(), mission.getTransportLegId(), mission.getParcels().iterator().next().parcelId());
    }

    private PickupAssignmentRequirements lockPickup(Mission mission) {
        if (mission.getParcels().size() != 1 || mission.getTransportLegId() == null) {
            throw new ConflictException("PICKUP_NOT_AVAILABLE", "Lien de collecte incompatible");
        }
        return shipments.lockUncollectedPickup(mission.getTenantId(), mission.getAgencyId(),
                mission.getTransportLegId(), mission.getParcels().iterator().next().parcelId());
    }

    private EmployeeView requirePickupDriver(TenantMembership me, DriverSnapshot driver) {
        var employee = tenants.findEmployee(me.tenantId(), driver.employeeId())
                .orElseThrow(() -> new NotFoundException("Chauffeur introuvable"));
        UUID scope = scopeOf(me);
        if (scope != null && !scope.equals(employee.agencyId())) {
            throw new NotFoundException("Chauffeur hors perimetre");
        }
        if (employee.role() != EmployeeRole.DRIVER || !"ACTIVE".equals(employee.status())
                || employee.userId() == null || driver.availability() != DriverAvailability.AVAILABLE) {
            throw new DomainException("DRIVER_NOT_AVAILABLE", "Chauffeur indisponible");
        }
        return employee;
    }

    private void requirePickupResources(DriverSnapshot driver, VehicleSnapshot vehicle, PickupAssignmentRequirements pickup) {
        // A driver on duty already has their own vehicle IN_USE, which remains assignable to them.
        if (vehicle.status() != VehicleStatus.AVAILABLE
                && !(vehicle.status() == VehicleStatus.IN_USE && vehicle.id().equals(driver.currentVehicleId()))) {
            throw new DomainException("VEHICLE_NOT_ASSIGNABLE", "Vehicule indisponible");
        }
        if ((pickup.fragile() && !driver.skills().contains("FRAGILE"))
                || (pickup.regulated() && !driver.skills().contains("ADR"))) {
            throw new DomainException("DRIVER_SKILL_REQUIRED", "Competence chauffeur requise");
        }
        if (pickup.weightKg().compareTo(vehicle.maxWeightKg()) > 0
                || (pickup.volumeM3() != null && pickup.volumeM3().compareTo(vehicle.maxVolumeM3()) > 0)) {
            throw new DomainException("VEHICLE_CAPACITY_EXCEEDED", "Capacite vehicule insuffisante");
        }
    }

    private void notifyPickupDriver(Mission mission, DriverAssignment assignment, String template, Instant now) {
        drivers.findDrivers(mission.getTenantId(), Set.of(assignment.getDriverId())).stream().findFirst()
                .flatMap(d -> tenants.findEmployee(mission.getTenantId(), d.employeeId()))
                .filter(e -> e.userId() != null)
                .ifPresent(e -> events.publishEvent(new PickupDriverNotification(mission.getTenantId(), e.userId(),
                        mission.getId(), assignment.getId(), template, now)));
    }

    private void notifyPickupDispatcher(Mission mission, DriverAssignment assignment, String template, Instant now) {
        if (assignment.getAssignedBy() == null) return;
        tenants.findEmployee(mission.getTenantId(), assignment.getAssignedBy())
                .filter(e -> e.userId() != null && "ACTIVE".equals(e.status()))
                .filter(e -> e.role() == EmployeeRole.ADMIN || e.role() == EmployeeRole.DISPATCHER)
                .filter(e -> e.role() == EmployeeRole.ADMIN || e.agencyId() == null || e.agencyId().equals(mission.getAgencyId()))
                .ifPresent(e -> events.publishEvent(new org.saas.logisphere.dispatch.dto.PickupDispatcherNotification(
                        mission.getTenantId(), e.userId(), mission.getId(), assignment.getId(), template, now,
                        ("PICKUP_FAILED".equals(template) || "DELIVERY_FAILED".equals(template)) ? mission.getFailureReason() : null)));
    }

    /** Public inter-module seam; caller must keep the transaction open for scan/proof/confirmation. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public org.saas.logisphere.dispatch.dto.PickupExecution lockPickupExecution(
            UUID userId, UUID tenantId, UUID missionId, boolean allowCompleted) {
        DriverSnapshot driver = requireMyDriver(userId, tenantId);
        Mission mission = requireMyMission(tenantId, driver, missionId);
        if (!isLinkedPickup(mission) || mission.getParcels().size() != 1 || mission.getTransportLegId() == null) {
            throw new NotFoundException("Collecte introuvable");
        }
        var assignment = mission.activeAssignment().orElseThrow();
        if (assignment.getStatus() != org.saas.logisphere.dispatch.dto.AssignmentStatus.ACCEPTED
                || (mission.getStatus() != MissionStatus.IN_PROGRESS
                    && !(allowCompleted && mission.getStatus() == MissionStatus.COMPLETED))) {
            throw new ConflictException("PICKUP_NOT_IN_PROGRESS", "Collecte non demarree ou terminee");
        }
        if (mission.getStatus() == MissionStatus.IN_PROGRESS && driver.availability() != DriverAvailability.ON_MISSION) {
            throw new ConflictException("PICKUP_NOT_IN_PROGRESS", "Chauffeur hors execution");
        }
        return new org.saas.logisphere.dispatch.dto.PickupExecution(tenantId, missionId, mission.getAgencyId(),
                mission.getTransportLegId(), mission.getParcels().iterator().next().parcelId(), assignment.getId(),
                driver.employeeId(), driver.id(), mission.getStatus());
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public org.saas.logisphere.dispatch.dto.DeliveryExecution lockDeliveryExecution(UUID userId, UUID tenantId, UUID missionId) {
        return lockDeliveryExecution(userId, tenantId, missionId, false);
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public org.saas.logisphere.dispatch.dto.DeliveryExecution lockDeliveryExecution(UUID userId, UUID tenantId, UUID missionId,
            boolean allowCompleted) {
        var driver = requireMyDriver(userId, tenantId);
        var mission = requireMyMission(tenantId, driver, missionId);
        if (!isLinkedDelivery(mission) || mission.getParcels().size() != 1 || mission.getTransportLegId() == null)
            throw new NotFoundException("Livraison introuvable");
        var assignment = mission.activeAssignment().orElseThrow();
        if (assignment.getStatus() != org.saas.logisphere.dispatch.dto.AssignmentStatus.ACCEPTED
                || !(allowCompleted && (mission.getStatus() == MissionStatus.COMPLETED || mission.getStatus() == MissionStatus.FAILED))
                && (mission.getStatus() != MissionStatus.IN_PROGRESS || driver.availability() != DriverAvailability.ON_MISSION
                || !Objects.equals(driver.currentVehicleId(), assignment.getVehicleId()))) {
            throw new ConflictException("DELIVERY_NOT_IN_PROGRESS", "Livraison non demarree");
        }
        var parcel = mission.getParcels().iterator().next();
        return new org.saas.logisphere.dispatch.dto.DeliveryExecution(tenantId, missionId, mission.getAgencyId(),
                mission.getTransportLegId(), parcel.parcelId(), assignment.getId(), driver.employeeId(), driver.id(),
                parcel.scannedAt() != null, parcel.scannedAt(), mission.getDeliveryDepartedAt(), mission.getStatus(), mission.getRetryOfMissionId());
    }

    /** Records loading, not successful delivery. The mission stays IN_PROGRESS. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void recordDeliveryLoad(UUID userId, UUID tenantId, UUID missionId, UUID assignmentId, Instant occurredAt) {
        var ctx = lockDeliveryExecution(userId, tenantId, missionId);
        if (!ctx.assignmentId().equals(assignmentId) || ctx.loaded()) {
            throw new ConflictException("DELIVERY_LOAD_ALREADY_RECORDED", "Chargement deja enregistre");
        }
        var mission = missions.lockByIdAndTenantId(missionId, tenantId).orElseThrow();
        mission.scanParcel(ctx.parcelId(), occurredAt);
        missions.saveAndFlush(mission);
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void recordDeliveryDeparture(UUID userId, UUID tenantId, UUID missionId, UUID assignmentId, Instant occurredAt) {
        var ctx = lockDeliveryExecution(userId, tenantId, missionId);
        if (!ctx.assignmentId().equals(assignmentId)) throw new ConflictException("STALE_ASSIGNMENT", "Affectation modifiee");
        var mission = missions.lockByIdAndTenantId(missionId, tenantId).orElseThrow();
        var info = shipments.deliveryFailureInfo(tenantId, ctx.agencyId(), ctx.legId(), ctx.parcelId());
        if (missions.executedDeliveryCount(tenantId, ctx.parcelId()) >= info.maxAttempts())
            throw new ConflictException("DELIVERY_ATTEMPT_LIMIT", "Plafond atteint");
        if (ctx.retryOfMissionId() != null) {
            var source = missions.findByIdAndTenantId(ctx.retryOfMissionId(), tenantId).orElseThrow();
            if (occurredAt.isBefore(source.getDeliveryFailedAt()) || !occurredAt.isAfter(source.getDeliveryDepartedAt()))
                throw new DomainException("DELIVERY_TIME_INVALID", "Depart anterieur au dernier echec");
        }
        mission.recordDeliveryDeparture(occurredAt);
        missions.saveAndFlush(mission);
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void completeDelivered(UUID userId, UUID tenantId, UUID missionId, UUID assignmentId) {
        var ctx = lockDeliveryExecution(userId, tenantId, missionId);
        if (!ctx.assignmentId().equals(assignmentId) || ctx.departedAt() == null)
            throw new ConflictException("DELIVERY_NOT_DEPARTED", "Depart obligatoire");
        var mission = missions.lockByIdAndTenantId(missionId, tenantId).orElseThrow();
        mission.complete();
        finishForDriver(tenantId, ctx.driverId(), missionId);
        missions.saveAndFlush(mission);
        events.publishEvent(new MissionCompleted(missionId, tenantId, "COMPLETED", clock.instant()));
        events.publishEvent(AuditRecord.of(tenantId, userId, "MISSION_COMPLETED", "MISSION", missionId));
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void finishFailedDelivery(UUID userId, UUID tenantId, UUID missionId, UUID assignmentId,
            String reason, String comment, UUID photoId, Instant occurredAt) {
        var ctx = lockDeliveryExecution(userId, tenantId, missionId);
        if (!ctx.assignmentId().equals(assignmentId) || ctx.departedAt() == null)
            throw new ConflictException("DELIVERY_NOT_DEPARTED", "Depart obligatoire");
        var mission = missions.lockByIdAndTenantId(missionId, tenantId).orElseThrow();
        mission.recordDeliveryFailure(occurredAt, comment, photoId);
        failMission(userId, tenantId, mission, ctx.driverId(), reason);
        notifyPickupDispatcher(mission, mission.activeAssignment().orElseThrow(), "DELIVERY_FAILED", clock.instant());
    }

    @Transactional(readOnly = true)
    public PageResponse<org.saas.logisphere.dispatch.dto.DeliveryFailureView> deliveryFailures(UUID userId, UUID tenantId, int page, int size) {
        var me = tenants.requireMembership(tenantId, userId, PLANNERS);
        return PageResponse.of(missions.deliveryFailures(tenantId, scopeOf(me), PageRequest.of(Math.max(0, page), PageResponse.clampSize(size))), m -> {
            var parcel = m.getParcels().iterator().next().parcelId();
            var info = shipments.deliveryFailureInfo(tenantId, m.getAgencyId(), m.getTransportLegId(), parcel);
            long attempts = missions.executedDeliveryCount(tenantId, parcel);
            boolean active = missions.activeDeliveryCount(tenantId, parcel) > 0;
            boolean decision = attempts >= info.maxAttempts();
            return new org.saas.logisphere.dispatch.dto.DeliveryFailureView(m.getId(), m.getVersion(), info.shipmentId(), parcel,
                    m.getAgencyId(), info.trackingNumber(), m.getDeliveryFailedAt(), m.getFailureReason(), m.getDeliveryFailureComment(),
                    m.getDeliveryFailurePhotoId(), attempts, info.maxAttempts(), active, decision, !active && !decision);
        });
    }

    public void authorizeDeliveryProofReader(UUID userId, UUID tenantId, UUID missionId) {
        TenantMembership me = tenants.requireMembership(tenantId, userId, PLANNERS);
        Mission mission = requireMission(me, missionId);
        if (!isLinkedDelivery(mission)) throw new NotFoundException("Livraison introuvable");
    }

    /** Called only by tracking after the verified scan and private proof checks in its transaction. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void completeCollectedPickup(UUID userId, UUID tenantId, UUID missionId, UUID assignmentId, Instant occurredAt) {
        var ctx = lockPickupExecution(userId, tenantId, missionId, false);
        if (!ctx.assignmentId().equals(assignmentId)) throw new ConflictException("STALE_ASSIGNMENT", "Affectation modifiee");
        var mission = missions.lockByIdAndTenantId(missionId, tenantId).orElseThrow();
        mission.scanParcel(ctx.parcelId(), occurredAt);
        mission.complete();
        finishForDriver(tenantId, ctx.driverId(), missionId);
        missions.saveAndFlush(mission);
        notifyPickupDispatcher(mission, mission.activeAssignment().orElseThrow(), "PICKUP_COMPLETED", clock.instant());
        events.publishEvent(new MissionCompleted(missionId, tenantId, "COMPLETED", clock.instant()));
        events.publishEvent(AuditRecord.of(tenantId, userId, "MISSION_COMPLETED", "MISSION", missionId));
    }

    @Transactional
    public org.saas.logisphere.shipment.dto.PickupContact pickupContact(UUID userId, UUID tenantId, UUID missionId) {
        var driver = requireMyDriver(userId, tenantId);
        var mission = requireMyMission(tenantId, driver, missionId);
        if (!isLinkedPickup(mission) || mission.getStatus() != MissionStatus.IN_PROGRESS
                || mission.activeAssignment().orElseThrow().getStatus() != org.saas.logisphere.dispatch.dto.AssignmentStatus.ACCEPTED) {
            throw new NotFoundException("Contact indisponible hors execution");
        }
        return shipments.pickupContact(tenantId, mission.getAgencyId(), mission.getTransportLegId(),
                mission.getParcels().iterator().next().parcelId());
    }

    private DriverSnapshot requireMyDriver(UUID userId, UUID tenantId) {
        TenantMembership me = tenants.requireMembership(tenantId, userId, EmployeeRole.DRIVER);
        if (me.role() != EmployeeRole.DRIVER) throw new org.saas.logisphere.shared.domain.ForbiddenOperationException("Espace chauffeur uniquement");
        return drivers.findByEmployee(tenantId, me.employeeId())
                .orElseThrow(() -> new NotFoundException("Aucun dossier chauffeur pour cet utilisateur"));
    }

    /** Mission dont le chauffeur a l'affectation active ; sinon 404 (RG-DRV-01, ne révèle pas son existence). */
    private Mission requireMyMission(UUID tenantId, DriverSnapshot me, UUID missionId) {
        return missions.lockByIdAndTenantId(missionId, tenantId)
                .filter(m -> m.activeAssignment().map(a -> a.getDriverId().equals(me.id())).orElse(false))
                .orElseThrow(() -> new NotFoundException("Mission introuvable : " + missionId));
    }

    private void finishForDriver(UUID tenantId, UUID driverId, UUID missionId) {
        if (missions.countOtherInProgressForDriver(tenantId, driverId, missionId) == 0) {
            drivers.finishMission(tenantId, driverId);
        }
    }

    private void requireNoOverlap(UUID tenantId, Mission mission, UUID driverId, UUID vehicleId) {
        boolean conflict = missions.findConflictingMissions(tenantId, mission.getScheduledDate(), driverId,
                        vehicleId, mission.getId()).stream()
                .anyMatch(mission::overlaps);
        if (conflict) {
            throw new ConflictException("ASSIGNMENT_CONFLICT",
                    "Le chauffeur ou le véhicule a déjà une affectation sur un créneau qui se chevauche");
        }
    }

    private void requireAgency(UUID tenantId, UUID agencyId) {
        if (agencyId != null && !carriers.isActiveAgency(tenantId, agencyId)) {
            throw new DomainException("AGENCY_NOT_FOUND", "Agence inconnue ou fermée : " + agencyId);
        }
    }

    private static void requireVersion(Mission mission, Long expected) {
        if (expected != null && !Objects.equals(mission.getVersion(), expected)) {
            throw new ConflictException("STALE_VERSION", "La mission a été modifiée entre-temps ; rechargez et réessayez");
        }
    }

    private MissionView detail(Mission mission) {
        List<Mission> one = List.of(mission);
        return view(mission, driverNames(tenantOf(mission), one), vehiclePlates(tenantOf(mission), one), true);
    }

    private static UUID tenantOf(Mission mission) {
        return mission.getTenantId();
    }

    private Map<UUID, String> driverNames(UUID tenantId, Collection<Mission> list) {
        Set<UUID> ids = new HashSet<>();
        list.forEach(m -> m.getAssignments().forEach(a -> ids.add(a.getDriverId())));
        Map<UUID, String> names = new HashMap<>();
        drivers.findDrivers(tenantId, ids).forEach(d -> names.put(d.id(), d.displayName()));
        return names;
    }

    private Map<UUID, String> vehiclePlates(UUID tenantId, Collection<Mission> list) {
        Set<UUID> ids = new HashSet<>();
        list.forEach(m -> m.getAssignments().forEach(a -> {
            if (a.getVehicleId() != null) {
                ids.add(a.getVehicleId());
            }
        }));
        return fleet.findVehicles(tenantId, ids).stream()
                .collect(Collectors.toMap(VehicleSnapshot::id, VehicleSnapshot::plateNumber));
    }

    private static MissionView view(Mission m, Map<UUID, String> names, Map<UUID, String> plates, boolean withHistory) {
        Function<DriverAssignment, AssignmentView> toView = a -> new AssignmentView(a.getId(), a.getDriverId(),
                names.get(a.getDriverId()), a.getVehicleId(), plates.get(a.getVehicleId()), a.getStatus(),
                a.getAssignedBy(), a.getAssignedAt(), a.getRespondedAt(), a.getDeclineReason());
        return new MissionView(m.getId(), m.getType(), m.getStatus(), m.getLabel(), m.getAgencyId(),
                m.getScheduledDate(), m.getWindowStart(), m.getWindowEnd(), m.getRouteOrder(), m.getTransportLegId(),
                m.getFailureReason(), m.getCancelReason(), m.getParcels().size(),
                m.activeAssignment().map(toView).orElse(null),
                withHistory ? m.getAssignments().stream().map(toView).toList() : List.of(),
                m.getCreatedAt(), m.getUpdatedAt(), m.getVersion(),
                (int) m.getParcels().stream().filter(p -> p.scannedAt() != null).count(), m.getDeliveryDepartedAt(), m.getRetryOfMissionId());
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }
}
