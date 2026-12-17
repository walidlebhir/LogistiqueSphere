package org.saas.logisphere.shipment.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Événement : un incident a été déclaré (IncidentReported, spéc. 08 §5).
 * Écouté par fleet : une panne ou un accident met le véhicule hors service.
 *
 * @param type type d'incident (nom de {@link IncidentType})
 */
public record IncidentReported(UUID incidentId, UUID tenantId, String type, UUID vehicleId, UUID missionId,
                               UUID shipmentId, UUID reportedByEmployeeId, Instant occurredAt) {
}
