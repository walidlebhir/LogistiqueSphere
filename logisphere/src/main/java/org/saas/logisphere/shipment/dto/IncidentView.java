package org.saas.logisphere.shipment.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Incident tel que renvoyé à l'application Business et à l'app chauffeur. */
public record IncidentView(UUID id, IncidentType type, IncidentStatus status, String description,
                           UUID vehicleId, UUID missionId, UUID shipmentId, List<String> evidenceUrls,
                           UUID reportedByEmployeeId, Instant createdAt, Instant escalatedAt, Instant resolvedAt,
                           String resolutionNote) {
}
