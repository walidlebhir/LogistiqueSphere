package org.saas.logisphere.audit.dto;

import java.time.Instant;
import java.util.UUID;

/** Entrée du journal d'audit telle que l'administrateur la consulte (US-ADM-11). */
public record AuditEventView(UUID id, UUID actorUserId, String action, String entityType, UUID entityId,
                             String details, Instant occurredAt) {
}
