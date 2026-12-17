package org.saas.logisphere.dispatch.dto;

import java.time.Instant;
import java.util.UUID;

/** Affectation (active ou historique) d'une mission. */
public record AssignmentView(UUID id, UUID driverId, String driverName, UUID vehicleId, String vehiclePlate,
                             AssignmentStatus status, UUID assignedByEmployeeId, Instant assignedAt,
                             Instant respondedAt, String declineReason) {
}
