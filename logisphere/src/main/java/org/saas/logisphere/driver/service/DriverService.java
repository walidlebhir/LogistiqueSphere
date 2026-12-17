package org.saas.logisphere.driver.service;

import org.saas.logisphere.driver.dto.AssignVehicleRequest;
import org.saas.logisphere.driver.dto.CreateDriverRequest;
import org.saas.logisphere.driver.dto.DriverAvailability;
import org.saas.logisphere.driver.dto.DriverAvailabilityChanged;
import org.saas.logisphere.driver.dto.DriverSnapshot;
import org.saas.logisphere.driver.dto.DriverSummary;
import org.saas.logisphere.driver.dto.DriverView;
import org.saas.logisphere.driver.dto.UpdateDriverRequest;
import org.saas.logisphere.driver.infrastructure.entity.Driver;
import org.saas.logisphere.driver.infrastructure.repository.DriverRepository;
import org.saas.logisphere.fleet.dto.DocumentAlert;
import org.saas.logisphere.fleet.dto.VehicleSnapshot;
import org.saas.logisphere.fleet.service.FleetService;
import org.saas.logisphere.shared.domain.AuditRecord;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.NotFoundException;
import org.saas.logisphere.tenant.dto.EmployeeRole;
import org.saas.logisphere.tenant.dto.EmployeeView;
import org.saas.logisphere.tenant.dto.TenantMembership;
import org.saas.logisphere.tenant.service.TenantService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Chauffeurs d'un transporteur (spéc. 08 chauffeur, 09 responsable flotte).
 * <p>
 * Droits : dossier chauffeur en écriture ADMIN et FLEET_MANAGER, en lecture aussi DISPATCHER (matrice spéc. 04) ;
 * le chauffeur lui-même (rôle DRIVER) lit son dossier et démarre / termine son service via {@code /drivers/me}.
 * Le chauffeur est toujours un employé du même tenant (module tenant), jamais d'un autre (404).
 */
@Service
@Transactional(readOnly = true)
public class DriverService {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final EmployeeRole[] READERS = {EmployeeRole.FLEET_MANAGER, EmployeeRole.DISPATCHER};
    private static final EmployeeRole[] WRITERS = {EmployeeRole.FLEET_MANAGER};
    private static final int ALERT_HORIZON_DAYS = 30;

    private final DriverRepository drivers;
    private final TenantService tenants;
    private final FleetService fleet;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    DriverService(DriverRepository drivers, TenantService tenants, FleetService fleet,
                  ApplicationEventPublisher events, Clock clock) {
        this.drivers = drivers;
        this.tenants = tenants;
        this.fleet = fleet;
        this.events = events;
        this.clock = clock;
    }

    // ================================================================ Dossier chauffeur (Business)

    /** Liste des chauffeurs, filtrable par disponibilité. Rôles : ADMIN, FLEET_MANAGER, DISPATCHER. */
    public List<DriverView> list(UUID userId, UUID tenantId, DriverAvailability availability) {
        tenants.requireMembership(tenantId, userId, READERS);
        List<Driver> list = availability == null ? drivers.findAllByTenantId(tenantId)
                : drivers.findAllByTenantIdAndAvailability(tenantId, availability);
        return views(tenantId, list).stream()
                .sorted(Comparator.comparing((DriverView d) -> Objects.toString(d.lastName(), ""))
                        .thenComparing(d -> Objects.toString(d.firstName(), "")))
                .toList();
    }

    public DriverView get(UUID userId, UUID tenantId, UUID driverId) {
        tenants.requireMembership(tenantId, userId, READERS);
        return views(tenantId, List.of(requireDriver(tenantId, driverId))).getFirst();
    }

    /**
     * Crée le dossier d'un employé DRIVER du tenant (US-FLT-06). Un seul dossier par employé (409).
     */
    @Transactional
    public DriverView create(UUID userId, UUID tenantId, CreateDriverRequest request) {
        tenants.requireMembership(tenantId, userId, WRITERS);
        EmployeeView employee = tenants.findEmployee(tenantId, request.employeeId())
                .orElseThrow(() -> new NotFoundException("Employé introuvable : " + request.employeeId()));
        if (employee.role() != EmployeeRole.DRIVER) {
            throw new DomainException("EMPLOYEE_NOT_DRIVER", "L'employé doit avoir le rôle DRIVER");
        }
        if ("DISABLED".equals(employee.status())) {
            throw new DomainException("EMPLOYEE_DISABLED", "L'employé est désactivé");
        }
        if (drivers.findByEmployeeId(employee.id()).isPresent()) {
            throw new ConflictException("DRIVER_ALREADY_EXISTS", "Cet employé a déjà un dossier chauffeur");
        }
        Driver driver = Driver.enroll(tenantId, employee.id());
        driver.updateLicense(blankToNull(request.licenseNumber()),
                LicenseRules.format(LicenseRules.normalize(request.licenseCategories())), request.licenseExpiry());
        driver.updateSkills(skillsJson(request.skills()));
        drivers.save(driver);
        events.publishEvent(AuditRecord.of(tenantId, userId, "DRIVER_CREATED", "DRIVER", driver.getId()));
        return views(tenantId, List.of(driver)).getFirst();
    }

    /** Met à jour permis et compétences. Verrou optimiste : version périmée → 409. */
    @Transactional
    public DriverView update(UUID userId, UUID tenantId, UUID driverId, UpdateDriverRequest request) {
        tenants.requireMembership(tenantId, userId, WRITERS);
        Driver driver = requireDriver(tenantId, driverId);
        requireVersion(driver, request.version());
        driver.updateLicense(blankToNull(request.licenseNumber()),
                LicenseRules.format(LicenseRules.normalize(request.licenseCategories())), request.licenseExpiry());
        driver.updateSkills(skillsJson(request.skills()));
        // Le véhicule habituel doit rester compatible avec les nouvelles catégories.
        if (driver.getCurrentVehicleId() != null) {
            fleet.findVehicle(tenantId, driver.getCurrentVehicleId(), today())
                    .ifPresent(v -> requireCompatible(driver, v));
        }
        events.publishEvent(AuditRecord.of(tenantId, userId, "DRIVER_UPDATED", "DRIVER", driverId));
        drivers.saveAndFlush(driver);
        return views(tenantId, List.of(driver)).getFirst();
    }

    /** Véhicule habituel (US-FLT-07) : même tenant, permis compatible (RG-FLT-02), chauffeur hors service. */
    @Transactional
    public DriverView assignVehicle(UUID userId, UUID tenantId, UUID driverId, AssignVehicleRequest request) {
        tenants.requireMembership(tenantId, userId, WRITERS);
        Driver driver = requireDriver(tenantId, driverId);
        UUID vehicleId = request == null ? null : request.vehicleId();
        if (vehicleId != null) {
            VehicleSnapshot vehicle = fleet.findVehicle(tenantId, vehicleId, today())
                    .orElseThrow(() -> new NotFoundException("Véhicule introuvable : " + vehicleId));
            requireCompatible(driver, vehicle);
        }
        driver.assignHabitualVehicle(vehicleId);
        events.publishEvent(new AuditRecord(tenantId, userId, "DRIVER_VEHICLE_ASSIGNED", "DRIVER", driverId,
                vehicleId == null ? Map.of() : Map.of("vehicleId", vehicleId.toString())));
        drivers.saveAndFlush(driver);
        return views(tenantId, List.of(driver)).getFirst();
    }

    /** Alertes J-30 / J-7 / expirés sur les permis (US-FLT-06 CA2). Rôles : ADMIN, FLEET_MANAGER, DISPATCHER. */
    public List<DocumentAlert> licenseAlerts(UUID userId, UUID tenantId, Integer withinDays) {
        tenants.requireMembership(tenantId, userId, READERS);
        return licenseAlerts(tenantId, withinDays == null ? ALERT_HORIZON_DAYS : Math.max(0, Math.min(withinDays, 365)));
    }

    // ================================================================ Le chauffeur lui-même (app Driver)

    /** Mon dossier chauffeur dans ce tenant (rôle DRIVER). */
    public DriverView me(UUID userId, UUID tenantId) {
        return views(tenantId, List.of(requireMyDriver(userId, tenantId))).getFirst();
    }

    /**
     * Début de service (US-DRV-02) : permis valide (RG-DRV-03), véhicule du tenant affectable et compatible ;
     * le chauffeur passe AVAILABLE, le véhicule IN_USE.
     */
    @Transactional
    public DriverView startShift(UUID userId, UUID tenantId, UUID requestedVehicleId) {
        Driver driver = requireMyDriver(userId, tenantId);
        UUID vehicleId = requestedVehicleId != null ? requestedVehicleId : driver.getCurrentVehicleId();
        if (vehicleId == null) {
            throw new DomainException("VEHICLE_REQUIRED", "Choisissez le véhicule utilisé pour ce service");
        }
        if (driver.getAvailability() == DriverAvailability.AVAILABLE && vehicleId.equals(driver.getCurrentVehicleId())) {
            return views(tenantId, List.of(driver)).getFirst(); // déjà en service avec ce véhicule : idempotent
        }
        VehicleSnapshot vehicle = fleet.findVehicle(tenantId, vehicleId, today())
                .orElseThrow(() -> new NotFoundException("Véhicule introuvable : " + vehicleId));
        requireCompatible(driver, vehicle);
        // Changement de véhicule en cours de service : libérer l'ancien.
        if (driver.getAvailability() == DriverAvailability.AVAILABLE && driver.getCurrentVehicleId() != null) {
            fleet.release(tenantId, driver.getCurrentVehicleId());
        }
        driver.startShift(vehicleId, today());
        fleet.markInUse(tenantId, vehicleId);
        publishAvailability(driver);
        events.publishEvent(new AuditRecord(tenantId, userId, "DRIVER_SHIFT_STARTED", "DRIVER", driver.getId(),
                Map.of("vehicleId", vehicleId.toString())));
        drivers.saveAndFlush(driver);
        return views(tenantId, List.of(driver)).getFirst();
    }

    /** Fin de service : refusée pendant une mission (409/422) ; le véhicule redevient disponible. */
    @Transactional
    public DriverView endShift(UUID userId, UUID tenantId) {
        Driver driver = requireMyDriver(userId, tenantId);
        if (driver.getAvailability() == DriverAvailability.OFF_DUTY) {
            return views(tenantId, List.of(driver)).getFirst();
        }
        driver.endShift();
        if (driver.getCurrentVehicleId() != null) {
            fleet.release(tenantId, driver.getCurrentVehicleId());
        }
        publishAvailability(driver);
        events.publishEvent(AuditRecord.of(tenantId, userId, "DRIVER_SHIFT_ENDED", "DRIVER", driver.getId()));
        drivers.saveAndFlush(driver);
        return views(tenantId, List.of(driver)).getFirst();
    }

    // ================================================================ Pour le module dispatch

    /**
     * Verrouille le chauffeur (SELECT … FOR UPDATE) et renvoie sa vue de contrôle pour une affectation.
     * Doit être appelé dans la transaction du dispatch. Vide si inconnu ou d'un autre tenant.
     *
     * @param vehicle véhicule envisagé (peut être nul) : sert au contrôle de catégorie de permis
     */
    @Transactional
    public Optional<DriverSnapshot> lockForAssignment(UUID tenantId, UUID driverId, LocalDate day,
                                                      VehicleSnapshot vehicle) {
        return drivers.lockByTenantIdAndId(tenantId, driverId).map(d -> snapshot(tenantId, d, day, vehicle, null));
    }

    /** Dossier chauffeur de l'employé connecté (rôle DRIVER). Vide s'il n'en a pas dans ce tenant. */
    public Optional<DriverSnapshot> findByEmployee(UUID tenantId, UUID employeeId) {
        return drivers.findByTenantIdAndEmployeeId(tenantId, employeeId)
                .map(d -> snapshot(tenantId, d, today(), null, null));
    }

    /** Vues de plusieurs chauffeurs du tenant (affichage des affectations). */
    public List<DriverSnapshot> findDrivers(UUID tenantId, Collection<UUID> driverIds) {
        if (driverIds.isEmpty()) {
            return List.of();
        }
        List<Driver> list = drivers.findAllByTenantIdAndIdIn(tenantId, driverIds);
        Map<UUID, EmployeeView> employees = employeesOf(tenantId, list);
        return list.stream().map(d -> snapshot(tenantId, d, today(), null, employees.get(d.getEmployeeId()))).toList();
    }

    /** Démarrage d'une mission par le chauffeur : AVAILABLE → ON_MISSION (en service obligatoire). */
    @Transactional
    public void startMission(UUID tenantId, UUID driverId) {
        Driver driver = requireDriver(tenantId, driverId);
        DriverAvailability before = driver.getAvailability();
        driver.startMission();
        if (before != driver.getAvailability()) {
            publishAvailability(driver);
        }
    }

    /** Fin (ou échec) de mission : ON_MISSION → AVAILABLE. */
    @Transactional
    public void finishMission(UUID tenantId, UUID driverId) {
        Driver driver = requireDriver(tenantId, driverId);
        DriverAvailability before = driver.getAvailability();
        driver.finishMission();
        if (before != driver.getAvailability()) {
            publishAvailability(driver);
        }
    }

    /** Synthèse pour le tableau de bord : chauffeurs par disponibilité, permis à renouveler. */
    public DriverSummary summary(UUID tenantId) {
        Map<DriverAvailability, Long> byAvailability = new EnumMap<>(DriverAvailability.class);
        for (DriverAvailability a : DriverAvailability.values()) {
            byAvailability.put(a, 0L);
        }
        List<Driver> all = drivers.findAllByTenantId(tenantId);
        all.forEach(d -> byAvailability.merge(d.getAvailability(), 1L, Long::sum));
        return new DriverSummary(byAvailability, all.size(), licenseAlerts(tenantId, ALERT_HORIZON_DAYS).size());
    }

    /** Alertes permis du tenant, triées par urgence. */
    public List<DocumentAlert> licenseAlerts(UUID tenantId, int withinDays) {
        LocalDate today = today();
        List<Driver> list = drivers.findWithLicenseExpiringBefore(tenantId, today.plusDays(withinDays));
        Map<UUID, EmployeeView> employees = employeesOf(tenantId, list);
        List<DocumentAlert> alerts = new ArrayList<>();
        for (Driver d : list) {
            long daysLeft = ChronoUnit.DAYS.between(today, d.getLicenseExpiry());
            alerts.add(new DocumentAlert("DRIVER", d.getId(), displayName(employees.get(d.getEmployeeId())),
                    "DRIVING_LICENSE", d.getLicenseExpiry(), daysLeft, DocumentAlert.severityOf(daysLeft)));
        }
        alerts.sort(Comparator.comparingLong(DocumentAlert::daysLeft));
        return alerts;
    }

    // ================================================================ Interne

    private Driver requireMyDriver(UUID userId, UUID tenantId) {
        TenantMembership me = tenants.requireMembership(tenantId, userId, EmployeeRole.DRIVER);
        return drivers.findByTenantIdAndEmployeeId(tenantId, me.employeeId())
                .orElseThrow(() -> new NotFoundException("Aucun dossier chauffeur pour cet utilisateur"));
    }

    private Driver requireDriver(UUID tenantId, UUID driverId) {
        return drivers.findByTenantIdAndId(tenantId, driverId)
                .orElseThrow(() -> new NotFoundException("Chauffeur introuvable : " + driverId));
    }

    private static void requireCompatible(Driver driver, VehicleSnapshot vehicle) {
        if (!LicenseRules.canDrive(LicenseRules.parse(driver.getLicenseCategory()), vehicle.type())) {
            throw new DomainException("LICENSE_CATEGORY_MISMATCH", "Permis " + LicenseRules.requiredFor(vehicle.type())
                    + " requis pour ce véhicule (" + vehicle.type() + ")");
        }
    }

    private static void requireVersion(Driver driver, Long expected) {
        if (expected != null && !Objects.equals(driver.getVersion(), expected)) {
            throw new ConflictException("STALE_VERSION",
                    "Le dossier chauffeur a été modifié entre-temps ; rechargez et réessayez");
        }
    }

    private void publishAvailability(Driver driver) {
        events.publishEvent(new DriverAvailabilityChanged(driver.getId(), driver.getTenantId(),
                driver.getAvailability().name(), clock.instant()));
    }

    private Map<UUID, EmployeeView> employeesOf(UUID tenantId, List<Driver> list) {
        return tenants.findEmployees(tenantId, list.stream().map(Driver::getEmployeeId).toList()).stream()
                .collect(Collectors.toMap(EmployeeView::id, Function.identity()));
    }

    private List<DriverView> views(UUID tenantId, List<Driver> list) {
        Map<UUID, EmployeeView> employees = employeesOf(tenantId, list);
        Set<UUID> vehicleIds = list.stream().map(Driver::getCurrentVehicleId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> plates = fleet.findVehicles(tenantId, vehicleIds).stream()
                .collect(Collectors.toMap(VehicleSnapshot::id, VehicleSnapshot::plateNumber));
        LocalDate today = today();
        return list.stream().map(d -> {
            EmployeeView e = employees.get(d.getEmployeeId());
            return new DriverView(d.getId(), d.getEmployeeId(), e == null ? null : e.userId(),
                    e == null ? null : e.firstName(), e == null ? null : e.lastName(), e == null ? null : e.email(),
                    e == null ? null : e.status(), e == null ? null : e.agencyId(), d.getLicenseNumber(),
                    LicenseRules.parse(d.getLicenseCategory()).stream().map(Enum::name).toList(),
                    d.getLicenseExpiry(), d.hasValidLicenseOn(today), d.getCurrentVehicleId(),
                    plates.get(d.getCurrentVehicleId()), d.getAvailability(), skills(d.getSkills()), d.getVersion());
        }).toList();
    }

    private DriverSnapshot snapshot(UUID tenantId, Driver d, LocalDate day, VehicleSnapshot vehicle,
                                    EmployeeView employee) {
        EmployeeView e = employee != null ? employee : tenants.findEmployee(tenantId, d.getEmployeeId()).orElse(null);
        boolean canDrive = vehicle == null
                || LicenseRules.canDrive(LicenseRules.parse(d.getLicenseCategory()), vehicle.type());
        return new DriverSnapshot(d.getId(), d.getTenantId(), d.getEmployeeId(), displayName(e), d.getAvailability(),
                d.getCurrentVehicleId(), skills(d.getSkills()), d.hasValidLicenseOn(day), canDrive);
    }

    private static String displayName(EmployeeView e) {
        if (e == null) {
            return null;
        }
        String name = (Objects.toString(e.firstName(), "") + " " + Objects.toString(e.lastName(), "")).trim();
        return name.isEmpty() ? e.email() : name;
    }

    private static String skillsJson(List<String> skills) {
        if (skills == null || skills.isEmpty()) {
            return null;
        }
        return JSON.writeValueAsString(skills.stream().map(s -> s.trim().toUpperCase(Locale.ROOT).replace(' ', '_'))
                .distinct().sorted().toList());
    }

    private static List<String> skills(String json) {
        return json == null ? List.of() : JSON.readValue(json, new TypeReference<List<String>>() { });
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }
}
