package org.saas.logisphere.dispatch.dto;

import java.time.Instant;
import java.util.UUID;

/** Événement : le chauffeur a refusé une affectation ; alerte au dispatcher (US-DSP-05). */
public record AssignmentDeclined(UUID missionId, UUID tenantId, UUID driverId, String reason, Instant occurredAt) {
}
