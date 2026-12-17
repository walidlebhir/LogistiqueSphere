package org.saas.logisphere.audit.service;

import org.saas.logisphere.audit.dto.AuditEventView;
import org.saas.logisphere.audit.infrastructure.entity.AuditEvent;
import org.saas.logisphere.audit.infrastructure.repository.AuditEventRepository;
import org.saas.logisphere.shared.domain.AuditRecord;
import org.saas.logisphere.shared.web.PageResponse;
import org.saas.logisphere.tenant.dto.EmployeeRole;
import org.saas.logisphere.tenant.service.TenantService;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.util.UUID;

/**
 * Journal d'audit (RG-TR-60, US-ADM-11).
 * <ul>
 *   <li>Écriture : écoute <b>synchrone</b> des {@link AuditRecord} publiés par les autres modules. L'écouteur
 *   rejoint la transaction de l'émetteur : la trace est validée ou annulée avec l'action.</li>
 *   <li>Lecture : réservée aux ADMIN du tenant, paginée, du plus récent au plus ancien.</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class AuditService {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final AuditEventRepository events;
    private final TenantService tenants;
    private final Clock clock;

    AuditService(AuditEventRepository events, TenantService tenants, Clock clock) {
        this.events = events;
        this.tenants = tenants;
        this.clock = clock;
    }

    /** Enregistre une action sensible, dans la transaction de l'action elle-même. */
    @EventListener
    @Transactional
    public void on(AuditRecord record) {
        String details = record.details().isEmpty() ? null : JSON.writeValueAsString(record.details());
        events.save(AuditEvent.record(record.tenantId(), record.actorUserId(), record.action(), record.entityType(),
                record.entityId(), null, null, details, clock.instant()));
    }

    /** Journal du tenant, filtrable par code d'action. Rôle : ADMIN. */
    public PageResponse<AuditEventView> list(UUID userId, UUID tenantId, String action, int page, int size) {
        tenants.requireMembership(tenantId, userId, EmployeeRole.ADMIN);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), PageResponse.clampSize(size));
        var result = action == null || action.isBlank()
                ? events.findAllByTenantIdOrderByOccurredAtDesc(tenantId, pageable)
                : events.findAllByTenantIdAndActionOrderByOccurredAtDesc(tenantId, action.trim(), pageable);
        return PageResponse.of(result, e -> new AuditEventView(e.getId(), e.getActorUserId(), e.getAction(),
                e.getEntityType(), e.getEntityId(), e.getDetails(), e.getOccurredAt()));
    }
}
