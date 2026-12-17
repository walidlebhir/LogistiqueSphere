package org.saas.logisphere.shipment.service;

import org.saas.logisphere.shared.domain.AuditRecord;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.ForbiddenOperationException;
import org.saas.logisphere.shared.domain.NotFoundException;
import org.saas.logisphere.shared.web.PageResponse;
import org.saas.logisphere.shipment.dto.IncidentEscalated;
import org.saas.logisphere.shipment.dto.IncidentReported;
import org.saas.logisphere.shipment.dto.IncidentStatus;
import org.saas.logisphere.shipment.dto.IncidentType;
import org.saas.logisphere.shipment.dto.IncidentView;
import org.saas.logisphere.shipment.dto.ReportIncidentRequest;
import org.saas.logisphere.shipment.infrastructure.entity.Incident;
import org.saas.logisphere.shipment.infrastructure.repository.IncidentRepository;
import org.saas.logisphere.shipment.infrastructure.repository.ShipmentRepository;
import org.saas.logisphere.tenant.dto.EmployeeRole;
import org.saas.logisphere.tenant.dto.TenantMembership;
import org.saas.logisphere.tenant.service.TenantService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Incidents d'exploitation : perte, dommage, absent, panne, refus, retard, accident.
 * <p>
 * Droits (matrice spéc. 04) :
 * <ul>
 *   <li>déclarer : ADMIN, DISPATCHER, AGENT, FLEET_MANAGER, DRIVER ;</li>
 *   <li>consulter : tous les employés ; un chauffeur ne voit que les incidents qu'il a déclarés ;</li>
 *   <li>escalader : ADMIN, DISPATCHER ; résoudre : ADMIN, DISPATCHER, et FLEET_MANAGER pour une panne/accident.</li>
 * </ul>
 * Une panne ou un accident avec véhicule publie {@link IncidentReported} : le module fleet met le véhicule
 * hors service après validation de la transaction.
 */
@Service
@Transactional(readOnly = true)
public class IncidentService {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final EmployeeRole[] REPORTERS = {EmployeeRole.DISPATCHER, EmployeeRole.AGENT,
            EmployeeRole.FLEET_MANAGER, EmployeeRole.DRIVER};

    private final IncidentRepository incidents;
    private final ShipmentRepository shipments;
    private final TenantService tenants;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    IncidentService(IncidentRepository incidents, ShipmentRepository shipments, TenantService tenants,
                    ApplicationEventPublisher events, Clock clock) {
        this.incidents = incidents;
        this.shipments = shipments;
        this.tenants = tenants;
        this.events = events;
        this.clock = clock;
    }

    /** Déclare un incident (statut OPEN). Panne/accident : véhicule obligatoire. */
    @Transactional
    public IncidentView report(UUID userId, UUID tenantId, ReportIncidentRequest request) {
        TenantMembership me = tenants.requireMembership(tenantId, userId, REPORTERS);
        if ((request.type() == IncidentType.BREAKDOWN || request.type() == IncidentType.ACCIDENT)
                && request.vehicleId() == null) {
            throw new DomainException("VEHICLE_REQUIRED", "Le véhicule est obligatoire pour une panne ou un accident");
        }
        // Une expédition d'un autre transporteur est « introuvable » (RG-TR-12).
        if (request.shipmentId() != null && !shipments.existsByIdAndTenantId(request.shipmentId(), tenantId)) {
            throw new NotFoundException("Expédition introuvable : " + request.shipmentId());
        }
        String evidence = request.evidenceUrls() == null || request.evidenceUrls().isEmpty()
                ? null : JSON.writeValueAsString(request.evidenceUrls());
        Incident incident = incidents.save(Incident.report(tenantId, request.type(), request.shipmentId(), null,
                request.missionId(), request.vehicleId(), request.description().trim(), evidence, me.employeeId()));

        events.publishEvent(new IncidentReported(incident.getId(), tenantId, incident.getType().name(),
                incident.getVehicleId(), incident.getMissionId(), incident.getShipmentId(), me.employeeId(),
                clock.instant()));
        events.publishEvent(new AuditRecord(tenantId, userId, "INCIDENT_REPORTED", "INCIDENT", incident.getId(),
                Map.of("type", incident.getType().name())));
        return view(incident);
    }

    /** Liste paginée, la plus récente d'abord. Un chauffeur ne voit que ses propres déclarations. */
    public PageResponse<IncidentView> list(UUID userId, UUID tenantId, IncidentStatus status, IncidentType type,
                                           UUID vehicleId, UUID missionId, int page, int size) {
        TenantMembership me = tenants.requireMembership(tenantId, userId);
        UUID reportedBy = me.role() == EmployeeRole.DRIVER ? me.employeeId() : null;
        var result = incidents.search(tenantId, status, type, vehicleId, missionId, reportedBy,
                PageRequest.of(Math.max(page, 0), PageResponse.clampSize(size), Sort.by(Sort.Direction.DESC, "createdAt")));
        return PageResponse.of(result, IncidentService::view);
    }

    public IncidentView get(UUID userId, UUID tenantId, UUID incidentId) {
        TenantMembership me = tenants.requireMembership(tenantId, userId);
        Incident incident = requireIncident(tenantId, incidentId);
        if (me.role() == EmployeeRole.DRIVER && !incident.getReportedBy().equals(me.employeeId())) {
            throw new NotFoundException("Incident introuvable : " + incidentId);
        }
        return view(incident);
    }

    /** Escalade à l'administrateur. Rôles : ADMIN, DISPATCHER. */
    @Transactional
    public IncidentView escalate(UUID userId, UUID tenantId, UUID incidentId) {
        tenants.requireMembership(tenantId, userId, EmployeeRole.DISPATCHER);
        Incident incident = requireIncident(tenantId, incidentId);
        incident.escalate(clock.instant());
        events.publishEvent(new IncidentEscalated(incidentId, tenantId, clock.instant()));
        events.publishEvent(AuditRecord.of(tenantId, userId, "INCIDENT_ESCALATED", "INCIDENT", incidentId));
        return view(incident);
    }

    /** Résout l'incident avec un commentaire. Rôles : ADMIN, DISPATCHER ; FLEET_MANAGER pour panne/accident. */
    @Transactional
    public IncidentView resolve(UUID userId, UUID tenantId, UUID incidentId, String note) {
        TenantMembership me = tenants.requireMembership(tenantId, userId, EmployeeRole.DISPATCHER,
                EmployeeRole.FLEET_MANAGER);
        Incident incident = requireIncident(tenantId, incidentId);
        if (me.role() == EmployeeRole.FLEET_MANAGER && !incident.isVehicleFailure()) {
            throw new ForbiddenOperationException("Le responsable flotte ne résout que les pannes et accidents");
        }
        incident.resolve(clock.instant(), note);
        events.publishEvent(AuditRecord.of(tenantId, userId, "INCIDENT_RESOLVED", "INCIDENT", incidentId));
        return view(incident);
    }

    /** Pour les tableaux de bord : nombre d'incidents ouverts ou escaladés. */
    public long countOpen(UUID tenantId) {
        return incidents.countByTenantIdAndStatusIn(tenantId, List.of(IncidentStatus.OPEN, IncidentStatus.ESCALATED));
    }

    private Incident requireIncident(UUID tenantId, UUID incidentId) {
        return incidents.findByTenantIdAndId(tenantId, incidentId)
                .orElseThrow(() -> new NotFoundException("Incident introuvable : " + incidentId));
    }

    private static IncidentView view(Incident i) {
        List<String> evidence = i.getEvidenceUrls() == null ? List.of()
                : JSON.readValue(i.getEvidenceUrls(), new TypeReference<List<String>>() { });
        return new IncidentView(i.getId(), i.getType(), i.getStatus(), i.getDescription(), i.getVehicleId(),
                i.getMissionId(), i.getShipmentId(), evidence, i.getReportedBy(), i.getCreatedAt(),
                i.getEscalatedAt(), i.getResolvedAt(), i.getResolutionNote());
    }
}
