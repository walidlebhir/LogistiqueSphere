package org.saas.logisphere.dispatch.service;

import org.saas.logisphere.dispatch.infrastructure.repository.MissionRepository;
import org.saas.logisphere.shared.web.PageResponse;
import org.saas.logisphere.shipment.dto.PickupPlanningView;
import org.saas.logisphere.shipment.dto.PickupPlanningFilter;
import org.saas.logisphere.dispatch.dto.PickupPlanningQuery;
import org.saas.logisphere.dispatch.dto.AssignPickupAgencyRequest;
import org.saas.logisphere.shipment.dto.PickupAgencyAssignmentView;
import org.saas.logisphere.carrier.service.CarrierService;
import org.saas.logisphere.shared.domain.AuditRecord;
import org.saas.logisphere.shared.domain.NotFoundException;
import org.saas.logisphere.shipment.service.ShipmentService;
import org.saas.logisphere.tenant.dto.EmployeeRole;
import org.saas.logisphere.tenant.service.TenantService;
import org.springframework.stereotype.Service;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;

/** File de collectes distincte des missions existantes (US-DSP-01, RG-DSP-06). */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class PickupPlanningService {
    private final TenantService tenants;
    private final MissionRepository missions;
    private final ShipmentService shipments;
    private final CarrierService carriers;
    private final ApplicationEventPublisher events;
    private final DispatchService dispatch;

    PickupPlanningService(TenantService tenants, MissionRepository missions, ShipmentService shipments, CarrierService carriers,
                          ApplicationEventPublisher events, DispatchService dispatch) {
        this.tenants = tenants;
        this.missions = missions;
        this.shipments = shipments;
        this.carriers = carriers;
        this.events = events;
        this.dispatch = dispatch;
    }

    /** READ_COMMITTED : le contrôle des missions actives lit l'état après acquisition du verrou shipment. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public org.saas.logisphere.dispatch.dto.MissionView plan(UUID userId, UUID tenantId, UUID shipmentId,
                    org.saas.logisphere.dispatch.dto.PlanPickupRequest request) {
        var membership = tenants.requireMembership(tenantId, userId, EmployeeRole.ADMIN, EmployeeRole.DISPATCHER);
        UUID scope = membership.role() == EmployeeRole.DISPATCHER ? membership.agencyId() : null;
        var linked = shipments.prepareLinkedPickup(tenantId, shipmentId, scope, request.version());
        if (!carriers.lockActiveAgency(tenantId, linked.agencyId())) {
            throw new NotFoundException("Agence active introuvable");
        }
        return dispatch.createLinkedPickup(userId, tenantId, linked, request);
    }

    /** US-DSP-01, RG-DSP-06, RG-TR-12/42/60 : rattachement manuel initial réservé au périmètre global. */
    @Transactional
    public PickupAgencyAssignmentView assignAgency(UUID userId, UUID tenantId, UUID shipmentId, AssignPickupAgencyRequest request) {
        var membership = tenants.requireMembership(tenantId, userId, EmployeeRole.ADMIN, EmployeeRole.DISPATCHER);
        if (membership.role() == EmployeeRole.DISPATCHER && membership.agencyId() != null) {
            throw new NotFoundException("Expédition introuvable dans ce périmètre");
        }
        if (!carriers.lockActiveAgency(tenantId, request.agencyId())) {
            throw new NotFoundException("Agence active introuvable");
        }
        var result = shipments.assignPickupAgency(tenantId, shipmentId, request.agencyId(), request.version(),
                missions.activePickupParcelIds(tenantId));
        events.publishEvent(new AuditRecord(tenantId, userId, "SHIPMENT_AGENCY_ASSIGNED", "SHIPMENT", shipmentId,
                Map.of("agencyId", request.agencyId())));
        return result;
    }

    public PageResponse<PickupPlanningView> list(UUID userId, UUID tenantId, PickupPlanningQuery query, int page, int size) {
        var membership = tenants.requireMembership(tenantId, userId, EmployeeRole.ADMIN, EmployeeRole.DISPATCHER);
        UUID scope = membership.role() == EmployeeRole.DISPATCHER ? membership.agencyId() : null;
        UUID requested = query.agencyId();
        if (requested != null && ((scope != null && !scope.equals(requested))
                || !carriers.ownsAgency(tenantId, requested))) {
            throw new NotFoundException("Agence introuvable");
        }
        var timezone = ZoneId.of(tenants.getTenant(userId, tenantId).timezone());
        var filter = new PickupPlanningFilter(scope != null ? scope : requested, Boolean.TRUE.equals(query.unassigned()),
                query.status(), clean(query.zone()), clean(query.offer()),
                query.from() == null ? null : query.from().atStartOfDay(timezone).toInstant(),
                query.to() == null ? null : query.to().plusDays(1).atStartOfDay(timezone).toInstant());
        return shipments.pickupPlanning(tenantId, filter, missions.activePickupParcelIds(tenantId), page, size);
    }

    private static String clean(String value) {
        return value == null ? "" : value.strip();
    }
}
