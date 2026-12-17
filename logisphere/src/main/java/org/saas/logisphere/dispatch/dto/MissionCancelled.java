package org.saas.logisphere.dispatch.dto;

import java.time.Instant;
import java.util.UUID;

/** Événement : mission annulée ; le chauffeur affecté doit être notifié (US-DSP-10). */
public record MissionCancelled(UUID missionId, UUID tenantId, UUID driverId, String reason, Instant occurredAt) {
}
