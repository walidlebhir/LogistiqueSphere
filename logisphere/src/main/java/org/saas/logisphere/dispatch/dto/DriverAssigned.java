package org.saas.logisphere.dispatch.dto;

import java.time.Instant;
import java.util.UUID;

/** Événement : une mission a été proposée / affectée à un chauffeur (DriverAssigned, spéc. 06 §6). */
public record DriverAssigned(UUID missionId, UUID tenantId, UUID driverId, UUID vehicleId, String assignmentStatus,
                             Instant occurredAt) {
}
