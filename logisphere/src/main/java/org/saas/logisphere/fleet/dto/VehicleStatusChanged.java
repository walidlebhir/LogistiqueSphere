package org.saas.logisphere.fleet.dto;

import java.time.Instant;
import java.util.UUID;

/** Événement : le statut d'un véhicule a changé (VehicleStatusChanged, spéc. 09 §5). */
public record VehicleStatusChanged(UUID vehicleId, UUID tenantId, String previousStatus, String newStatus,
                                   Instant occurredAt) {
}
