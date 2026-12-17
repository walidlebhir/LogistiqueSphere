package org.saas.logisphere.driver.dto;

import java.time.Instant;
import java.util.UUID;

/** Événement : la disponibilité d'un chauffeur a changé (DriverOnDuty / fin de service, spéc. 08 §5). */
public record DriverAvailabilityChanged(UUID driverId, UUID tenantId, String availability, Instant occurredAt) {
}
