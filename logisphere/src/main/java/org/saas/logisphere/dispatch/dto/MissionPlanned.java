package org.saas.logisphere.dispatch.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Événement : une mission a été créée (MissionPlanned, spéc. 06 §6). */
public record MissionPlanned(UUID missionId, UUID tenantId, MissionType type, LocalDate scheduledDate,
                             Instant occurredAt) {
}
