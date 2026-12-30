package org.saas.logisphere.fleet.service;

import org.saas.logisphere.carrier.service.CarrierService;
import org.saas.logisphere.fleet.dto.CreateVehicleRequest;
import org.saas.logisphere.fleet.dto.DocumentAlert;
import org.saas.logisphere.fleet.dto.FleetSummary;
import org.saas.logisphere.fleet.dto.UpdateVehicleRequest;
import org.saas.logisphere.fleet.dto.VehicleRegistered;
import org.saas.logisphere.fleet.dto.VehicleSnapshot;
import org.saas.logisphere.fleet.dto.VehicleStatus;
import org.saas.logisphere.fleet.dto.VehicleStatusChanged;
import org.saas.logisphere.fleet.dto.VehicleStatusRequest;
import org.saas.logisphere.fleet.dto.VehicleType;
import org.saas.logisphere.fleet.dto.VehicleView;
import org.saas.logisphere.fleet.infrastructure.entity.Vehicle;
import org.saas.logisphere.fleet.infrastructure.repository.VehicleRepository;
import org.saas.logisphere.shared.domain.AuditRecord;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.NotFoundException;
import org.saas.logisphere.shared.web.PageResponse;
import org.saas.logisphere.subscription.service.SubscriptionService;
import org.saas.logisphere.tenant.dto.EmployeeRole;
import org.saas.logisphere.tenant.dto.TenantMembership;
import org.saas.logisphere.tenant.service.TenantService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Gestion de la flotte d'un transporteur (spéc. 09 — responsable flotte).
 * <p>
 * Droits (matrice spéc. 04) : écriture ADMIN et FLEET_MANAGER ; lecture aussi pour DISPATCHER.
 * Chaque méthode appelée par l'application commence par {@code tenants.requireMembership(...)} :
 * non-membre → 404, rôle insuffisant → 403. Toutes les requêtes sont filtrées par {@code tenant_id}.
 * <p>
 * Les méthodes « pour les autres modules » (sans {@code userId}) supposent que l'appelant a déjà vérifié
 * l'appartenance et le rôle de l'utilisateur.
 */


@Service
@Transactional(readOnly = true)
public class FleetService {

    private static final Logger log = LoggerFactory.getLogger(FleetService.class);
    /** Rôles autorisés à consulter la flotte (ADMIN est toujours autorisé). */
    private static final EmployeeRole[] READERS = {EmployeeRole.FLEET_MANAGER, EmployeeRole.DISPATCHER};
    private static final EmployeeRole[] WRITERS = {EmployeeRole.FLEET_MANAGER};
    static final String QUOTA_METRIC = "VEHICLES";
    static final int ALERT_HORIZON_DAYS = 30;

    private final VehicleRepository vehicles;
    private final TenantService tenants;
    private final CarrierService carriers;
    private final SubscriptionService subscriptions;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    FleetService(VehicleRepository vehicles, TenantService tenants, CarrierService carriers,
                 SubscriptionService subscriptions, ApplicationEventPublisher events, Clock clock) {
        this.vehicles = vehicles;
        this.tenants = tenants;
        this.carriers = carriers;
        this.subscriptions = subscriptions;
        this.events = events;
        this.clock = clock;
    }

    // ================================================================ Application Business

    /** Liste paginée et filtrable des véhicules. Rôles : ADMIN, FLEET_MANAGER, DISPATCHER. */
    public PageResponse<VehicleView> list(UUID userId, UUID tenantId, VehicleStatus status, VehicleType type,
                                          UUID agencyId, String search, boolean includeArchived, int page, int size) {
        tenants.requireMembership(tenantId, userId, READERS);
        String pattern = search == null || search.isBlank() ? null : "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
        var result = vehicles.search(tenantId, status, type, agencyId, includeArchived, pattern,
                PageRequest.of(Math.max(page, 0), PageResponse.clampSize(size), Sort.by("plateNumber")));
        return PageResponse.of(result, this::view);
    }

    public VehicleView get(UUID userId, UUID tenantId, UUID vehicleId) {
        tenants.requireMembership(tenantId, userId, READERS);
        return view(requireVehicle(tenantId, vehicleId));
    }

    /**
     * Enregistre un véhicule (US-FLT-01). Contrôles : immatriculation unique dans le tenant (409),
     * agence du tenant (422), quota VEHICLES de l'abonnement (403 QUOTA_EXCEEDED, RG-TR-50).
     */
    @Transactional
    public VehicleView register(UUID userId, UUID tenantId, CreateVehicleRequest request) {
        tenants.requireMembership(tenantId, userId, WRITERS);
        String plate = Vehicle.normalizePlate(request.plateNumber());
        if (vehicles.existsByTenantIdAndPlateNumber(tenantId, plate)) {
            throw new ConflictException("PLATE_ALREADY_EXISTS", "Un véhicule avec l'immatriculation " + plate + " existe déjà");
        }
        requireAgency(tenantId, request.agencyId());
        // Quota consommé dans la même transaction : annulé si l'enregistrement échoue ensuite.
        subscriptions.consume(tenantId, QUOTA_METRIC, 1);

        Vehicle vehicle = Vehicle.register(tenantId, plate, request.type(), request.maxWeightKg(),
                request.maxVolumeM3(), request.agencyId());
        vehicle.describe(request.label(), FleetJson.codes(request.equipment()), request.agencyId());
        vehicle.updateDocuments(request.insuranceExpiry(), request.inspectionExpiry());
        vehicles.save(vehicle);

        events.publishEvent(new VehicleRegistered(vehicle.getId(), tenantId, vehicle.getPlateNumber(),
                vehicle.getType(), clock.instant()));
        events.publishEvent(new AuditRecord(tenantId, userId, "VEHICLE_REGISTERED", "VEHICLE", vehicle.getId(),
                Map.of("plateNumber", vehicle.getPlateNumber(), "type", vehicle.getType().name())));
        return view(vehicle);
    }

    /** Modifie le dossier (capacité, agence, équipements, documents). Verrou optimiste : version périmée → 409. */
    @Transactional
    public VehicleView update(UUID userId, UUID tenantId, UUID vehicleId, UpdateVehicleRequest request) {
        tenants.requireMembership(tenantId, userId, WRITERS);
        Vehicle vehicle = requireVehicle(tenantId, vehicleId);
        requireVersion(vehicle, request.version());
        requireAgency(tenantId, request.agencyId());
        vehicle.changeCapacity(request.maxWeightKg(), request.maxVolumeM3());
        vehicle.describe(request.label(), FleetJson.codes(request.equipment()), request.agencyId());
        vehicle.updateDocuments(request.insuranceExpiry(), request.inspectionExpiry());
        events.publishEvent(AuditRecord.of(tenantId, userId, "VEHICLE_UPDATED", "VEHICLE", vehicleId));
        return view(vehicles.saveAndFlush(vehicle));
    }

    /** Envoie en entretien (US-FLT-02) : plus proposé au dispatcher. */
    @Transactional
    public VehicleView sendToMaintenance(UUID userId, UUID tenantId, UUID vehicleId, VehicleStatusRequest request) {
        return changeStatus(userId, tenantId, vehicleId, request, "VEHICLE_MAINTENANCE", Vehicle::sendToMaintenance);
    }

    /** Met hors service (panne, accident, document expiré). Motif obligatoire. */
    @Transactional
    public VehicleView putOutOfService(UUID userId, UUID tenantId, UUID vehicleId, VehicleStatusRequest request) {
        if (request == null || request.reason() == null || request.reason().isBlank()) {
            throw new DomainException("REASON_REQUIRED", "Le motif de mise hors service est obligatoire");
        }
        return changeStatus(userId, tenantId, vehicleId, request, "VEHICLE_OUT_OF_SERVICE", Vehicle::putOutOfService);
    }

    /** Remet en service ; refusé si un document est expiré (422 VEHICLE_DOCUMENT_EXPIRED). */
    @Transactional
    public VehicleView returnToService(UUID userId, UUID tenantId, UUID vehicleId, VehicleStatusRequest request) {
        LocalDate today = today();
        return changeStatus(userId, tenantId, vehicleId, request, "VEHICLE_RETURNED_TO_SERVICE",
                v -> v.returnToService(today));
    }

    /** Archive le véhicule (RG-FLT-03) et libère une unité du quota VEHICLES. */
    @Transactional
    public VehicleView archive(UUID userId, UUID tenantId, UUID vehicleId, VehicleStatusRequest request) {
        tenants.requireMembership(tenantId, userId, WRITERS);
        Vehicle vehicle = requireVehicle(tenantId, vehicleId);
        if (vehicle.isArchived()) {
            return view(vehicle);
        }
        requireVersion(vehicle, request == null ? null : request.version());
        VehicleStatus before = vehicle.getStatus();
        vehicle.archive(clock.instant());
        subscriptions.release(tenantId, QUOTA_METRIC, 1);
        publishStatusChange(vehicle, before);
        events.publishEvent(new AuditRecord(tenantId, userId, "VEHICLE_ARCHIVED", "VEHICLE", vehicleId,
                reasonDetails(request)));
        return view(vehicles.saveAndFlush(vehicle));
    }

    /** Alertes documentaires J-30 / J-7 / expirés des véhicules (US-FLT-04). Rôles : ADMIN, FLEET_MANAGER, DISPATCHER. */
    public List<DocumentAlert> documentAlerts(UUID userId, UUID tenantId, Integer withinDays) {
        tenants.requireMembership(tenantId, userId, READERS);
        return vehicleAlerts(tenantId, withinDays == null ? ALERT_HORIZON_DAYS : Math.max(0, Math.min(withinDays, 365)));
    }

    // ================================================================ Pour les autres modules

    /** Synthèse pour les tableaux de bord (compteurs par statut, documents à renouveler). */
    public FleetSummary summary(UUID tenantId) {
        Map<VehicleStatus, Long> byStatus = new EnumMap<>(VehicleStatus.class);
        for (VehicleStatus s : VehicleStatus.values()) {
            byStatus.put(s, 0L);
        }
        vehicles.countByStatus(tenantId).forEach(c -> byStatus.put(c.getStatus(), c.getTotal()));
        long total = byStatus.values().stream().mapToLong(Long::longValue).sum();
        return new FleetSummary(byStatus, total, vehicleAlerts(tenantId, ALERT_HORIZON_DAYS).size());
    }

    /** Alertes documentaires des véhicules du tenant, triées par urgence. */
    public List<DocumentAlert> vehicleAlerts(UUID tenantId, int withinDays) {
        LocalDate today = today();
        List<DocumentAlert> alerts = new ArrayList<>();
        for (Vehicle v : vehicles.findWithDocumentsExpiringBefore(tenantId, today.plusDays(withinDays))) {
            addAlert(alerts, v, "INSURANCE", v.getInsuranceExpiry(), today, withinDays);
            addAlert(alerts, v, "TECHNICAL_INSPECTION", v.getInspectionExpiry(), today, withinDays);
        }
        alerts.sort(Comparator.comparingLong(DocumentAlert::daysLeft));
        return alerts;
    }

    /** Véhicule du tenant à une date donnée, pour les contrôles d'affectation. Vide si inconnu ou autre tenant. */
    public Optional<VehicleSnapshot> findVehicle(UUID tenantId, UUID vehicleId, LocalDate day) {
        return vehicles.findByTenantIdAndId(tenantId, vehicleId).map(v -> snapshot(v, day));
    }

    /** Plusieurs véhicules du tenant (affichage des listes d'affectations). */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public Optional<VehicleSnapshot> lockForAssignment(UUID tenantId, UUID vehicleId, LocalDate day) {
        return vehicles.lockByTenantIdAndId(tenantId, vehicleId).map(v -> snapshot(v, day));
    }

    public List<VehicleSnapshot> findVehicles(UUID tenantId, java.util.Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        LocalDate today = today();
        return vehicles.findAllByTenantIdAndIdIn(tenantId, ids).stream().map(v -> snapshot(v, today)).toList();
    }

    /** Début de service d'un chauffeur avec ce véhicule : AVAILABLE → IN_USE (spéc. 09 §2). */
    @Transactional
    public void markInUse(UUID tenantId, UUID vehicleId) {
        Vehicle vehicle = vehicles.findByTenantIdAndId(tenantId, vehicleId)
                .orElseThrow(() -> new NotFoundException("Véhicule introuvable : " + vehicleId));
        if (!vehicle.isOperationalOn(today())) {
            throw new DomainException("VEHICLE_NOT_ASSIGNABLE",
                    "Véhicule indisponible (maintenance, hors service ou document expiré)");
        }
        VehicleStatus before = vehicle.getStatus();
        vehicle.markInUse();
        publishStatusChange(vehicle, before);
    }

    /** Fin de service : IN_USE → AVAILABLE. Sans effet si le véhicule a changé d'état entre-temps. */
    @Transactional
    public void release(UUID tenantId, UUID vehicleId) {
        vehicles.findByTenantIdAndId(tenantId, vehicleId).ifPresent(vehicle -> {
            VehicleStatus before = vehicle.getStatus();
            vehicle.release();
            publishStatusChange(vehicle, before);
        });
    }

    /**
     * Panne ou accident déclaré (US-DRV-11 CA2, US-FLT-05) : le véhicule passe hors service.
     * Idempotent ; un identifiant d'un autre tenant est ignoré.
     */
    @Transactional
    public void putOutOfServiceAfterIncident(UUID tenantId, UUID vehicleId, UUID incidentId) {
        vehicles.findByTenantIdAndId(tenantId, vehicleId)
                .filter(v -> !v.isArchived() && v.getStatus() != VehicleStatus.OUT_OF_SERVICE)
                .ifPresent(vehicle -> {
                    VehicleStatus before = vehicle.getStatus();
                    vehicle.putOutOfService();
                    publishStatusChange(vehicle, before);
                    events.publishEvent(new AuditRecord(tenantId, null, "VEHICLE_OUT_OF_SERVICE", "VEHICLE",
                            vehicleId, Map.of("incidentId", incidentId.toString())));
                });
    }

    /**
     * Traitement quotidien (US-FLT-04 CA2) : véhicules disponibles dont un document est expiré → hors service.
     * Appelé par {@link FleetDocumentExpiryJob}. Renvoie le nombre de véhicules mis hors service.
     */
    @Transactional
    public int putVehiclesWithExpiredDocumentsOutOfService() {
        List<Vehicle> expired = vehicles.findAvailableWithExpiredDocuments(today());
        for (Vehicle vehicle : expired) {
            VehicleStatus before = vehicle.getStatus();
            vehicle.putOutOfService();
            publishStatusChange(vehicle, before);
            events.publishEvent(new AuditRecord(vehicle.getTenantId(), null, "VEHICLE_OUT_OF_SERVICE", "VEHICLE",
                    vehicle.getId(), Map.of("reason", "DOCUMENT_EXPIRED")));
        }
        if (!expired.isEmpty()) {
            log.info("{} véhicule(s) mis hors service pour document expiré", expired.size());
        }
        return expired.size();
    }

    // ================================================================ Interne

    private VehicleView changeStatus(UUID userId, UUID tenantId, UUID vehicleId, VehicleStatusRequest request,
                                     String auditAction, Consumer<Vehicle> transition) {
        tenants.requireMembership(tenantId, userId, WRITERS);
        Vehicle vehicle = requireVehicle(tenantId, vehicleId);
        requireVersion(vehicle, request == null ? null : request.version());
        VehicleStatus before = vehicle.getStatus();
        transition.accept(vehicle);
        publishStatusChange(vehicle, before);
        events.publishEvent(new AuditRecord(tenantId, userId, auditAction, "VEHICLE", vehicleId, reasonDetails(request)));
        return view(vehicles.saveAndFlush(vehicle));
    }

    private void publishStatusChange(Vehicle vehicle, VehicleStatus before) {
        if (before != vehicle.getStatus()) {
            events.publishEvent(new VehicleStatusChanged(vehicle.getId(), vehicle.getTenantId(), before.name(),
                    vehicle.getStatus().name(), clock.instant()));
        }
    }

    private static Map<String, Object> reasonDetails(VehicleStatusRequest request) {
        return request == null || request.reason() == null || request.reason().isBlank()
                ? Map.of() : Map.of("reason", request.reason().trim());
    }

    private Vehicle requireVehicle(UUID tenantId, UUID vehicleId) {
        return vehicles.findByTenantIdAndId(tenantId, vehicleId)
                .orElseThrow(() -> new NotFoundException("Véhicule introuvable : " + vehicleId));
    }

    private void requireAgency(UUID tenantId, UUID agencyId) {
        if (agencyId != null && !carriers.isActiveAgency(tenantId, agencyId)) {
            throw new DomainException("AGENCY_NOT_FOUND", "Agence inconnue ou fermée : " + agencyId);
        }
    }

    /** Verrou optimiste explicite : la version lue par le client doit être la version courante (RG-FLT-04). */
    private static void requireVersion(Vehicle vehicle, Long expected) {
        if (expected != null && !Objects.equals(vehicle.getVersion(), expected)) {
            throw new ConflictException("STALE_VERSION",
                    "Le véhicule a été modifié entre-temps ; rechargez la fiche et réessayez");
        }
    }

    private static void addAlert(List<DocumentAlert> alerts, Vehicle v, String document, LocalDate expiresOn,
                                 LocalDate today, int withinDays) {
        if (expiresOn == null) {
            return;
        }
        long daysLeft = ChronoUnit.DAYS.between(today, expiresOn);
        if (daysLeft <= withinDays) {
            alerts.add(new DocumentAlert("VEHICLE", v.getId(), v.getPlateNumber(), document, expiresOn, daysLeft,
                    DocumentAlert.severityOf(daysLeft)));
        }
    }

    private VehicleSnapshot snapshot(Vehicle v, LocalDate day) {
        return new VehicleSnapshot(v.getId(), v.getTenantId(), v.getPlateNumber(), v.getType(), v.getStatus(),
                v.getMaxWeightKg(), v.getMaxVolumeM3(), v.isOperationalOn(day), v.getAgencyId());
    }

    private VehicleView view(Vehicle v) {
        LocalDate today = today();
        return new VehicleView(v.getId(), v.getPlateNumber(), v.getLabel(), v.getType(), v.getMaxWeightKg(),
                v.getMaxVolumeM3(), v.getAgencyId(), FleetJson.codes(v.getEquipment()), v.getInsuranceExpiry(),
                v.getInspectionExpiry(), v.getStatus(), !v.hasExpiredDocumentOn(today), v.isOperationalOn(today),
                v.getArchivedAt(), v.getCreatedAt(), v.getUpdatedAt(), v.getVersion());
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }
}
