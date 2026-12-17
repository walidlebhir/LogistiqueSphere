package org.saas.logisphere.audit.infrastructure.repository;

import org.saas.logisphere.audit.infrastructure.entity.AuditEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Journal d'audit : toujours lu dans le périmètre d'un tenant. */
public interface AuditEventRepository extends JpaRepository<AuditEvent, UUID> {

    List<AuditEvent> findAllByTenantIdAndOccurredAtBetweenOrderByOccurredAtAsc(UUID tenantId, Instant from, Instant to);

    Page<AuditEvent> findAllByTenantIdOrderByOccurredAtDesc(UUID tenantId, Pageable pageable);

    Page<AuditEvent> findAllByTenantIdAndActionOrderByOccurredAtDesc(UUID tenantId, String action, Pageable pageable);
}
