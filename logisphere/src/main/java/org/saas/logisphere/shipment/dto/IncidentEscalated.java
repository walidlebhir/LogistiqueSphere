package org.saas.logisphere.shipment.dto;

import java.time.Instant;
import java.util.UUID;

/** Événement : un incident a été escaladé à l'administrateur (IncidentEscalated, spéc. 06 §6). */
public record IncidentEscalated(UUID incidentId, UUID tenantId, Instant occurredAt) {
}
