package org.saas.logisphere.fleet.dto;

import java.time.Instant;
import java.util.UUID;

/** Événement : un véhicule a été enregistré (VehicleRegistered, spéc. 09 §5). */
public record VehicleRegistered(UUID vehicleId, UUID tenantId, String plateNumber, VehicleType type, Instant occurredAt) {
}
