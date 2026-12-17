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
    private final ApplicationEventPublisher events;
    private final Clock clock;

    DispatchService(MissionRepository missions, TenantService tenants, CarrierService carriers, FleetService fleet,
                    DriverService drivers, IncidentService incidents, ApplicationEventPublisher events, Clock clock) {
        this.missions = missions;
        this.tenants = tenants;
        this.carriers = carriers;
        this.fleet = fleet;
        this.drivers = drivers;
        this.incidents = incidents;
        this.events = events;
        this.clock = clock;
    }

    // ================================================================ Dispatcher (Business)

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

    /**
     * Replanifie (date, ordre de tournée, créneau, libellé). Si la mission a une affectation active et que la
     * nouvelle date / le nouveau créneau crée un chevauchement, la modification est refusée (409).
     */
    @Transactional
    public MissionView reschedule(UUID userId, UUID tenantId, UUID missionId, RescheduleMissionRequest request) {
        TenantMembership me = tenants.requireMembership(tenantId, userId, PLANNERS);
        Mission mission = requireMission(me, missionId);
        requireVersion(mission, request.version());
        mission.describe(request.label(), mission.getAgencyId());
        mission.reschedule(request.scheduledDate(), request.routeOrder(), request.windowStart(), request.windowEnd());
        Optional<DriverAssignment> active = mission.activeAssignment();
        if (active.isPresent()) {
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
        Mission mission = requireMission(me, missionId);
        requireVersion(mission, request.version());
        LocalDate day = mission.getScheduledDate();

        // 1. Chauffeur du tenant, verrouillé pour sérialiser les affectations concurrentes.
        DriverSnapshot driver = drivers.lockForAssignment(tenantId, request.driverId(), day, null)
                .orElseThrow(() -> new NotFoundException("Chauffeur introuvable : " + request.driverId()));
        UUID vehicleId = request.vehicleId() != null ? request.vehicleId() : driver.currentVehicleId();
        if (vehicleId == null) {
            throw new DomainException("VEHICLE_REQUIRED", "Choisissez un véhicule (le chauffeur n'a pas de véhicule habituel)");
        }
        // 2. Véhicule du tenant, affectable le jour de la mission (RG-FLT-01).
        VehicleSnapshot vehicle = fleet.findVehicle(tenantId, vehicleId, day)
                .orElseThrow(() -> new NotFoundException("Véhicule introuvable : " + vehicleId));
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
        // 4. Pas de chevauchement avec une autre affectation active (RG-DSP-02).
        requireNoOverlap(tenantId, mission, driver.id(), vehicleId);

        Instant now = clock.instant();
        mission.assign(driver.id(), vehicleId, me.employeeId(), now);
        if (request.directAcceptance()) {
            mission.acceptAssignment(driver.id(), now);
        }
        missions.saveAndFlush(mission);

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
        Mission mission = requireMission(me, missionId);
        UUID driverId = mission.activeAssignment().map(DriverAssignment::getDriverId).orElse(null);
        mission.cancel(reason);
        missions.saveAndFlush(mission);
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
        mission.declineAssignment(me.id(), clock.instant(), reason.trim());
        missions.saveAndFlush(mission);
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
        mission.fail(normalizedReason);
        finishForDriver(tenantId, me.id(), missionId);
        missions.saveAndFlush(mission);
        events.publishEvent(new MissionCompleted(missionId, tenantId, "FAILED", clock.instant()));
        events.publishEvent(new AuditRecord(tenantId, userId, "MISSION_FAILED", "MISSION", missionId,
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

    private DriverSnapshot requireMyDriver(UUID userId, UUID tenantId) {
        TenantMembership me = tenants.requireMembership(tenantId, userId, EmployeeRole.DRIVER);
        return drivers.findByEmployee(tenantId, me.employeeId())
                .orElseThrow(() -> new NotFoundException("Aucun dossier chauffeur pour cet utilisateur"));
    }

    /** Mission dont le chauffeur a l'affectation active ; sinon 404 (RG-DRV-01, ne révèle pas son existence). */
    private Mission requireMyMission(UUID tenantId, DriverSnapshot me, UUID missionId) {
        return missions.findByIdAndTenantId(missionId, tenantId)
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
                m.getCreatedAt(), m.getUpdatedAt(), m.getVersion());
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }
}
