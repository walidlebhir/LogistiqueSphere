package org.saas.logisphere.dispatch.dto;

import java.time.Instant;
import java.util.UUID;

/** Une mission est terminée (réussie ou en échec). */
public record MissionCompleted(UUID missionId, UUID tenantId, String outcome, Instant occurredAt) {
}
