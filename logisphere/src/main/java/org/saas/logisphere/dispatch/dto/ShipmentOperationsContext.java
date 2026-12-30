package org.saas.logisphere.dispatch.dto;

import org.saas.logisphere.shipment.dto.ShipmentOperationsDetails;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Internal authorized context for Tracking's read-only history composition. */
public record ShipmentOperationsContext(ShipmentOperationsDetails shipment, List<MissionView> missions,
        Map<UUID, FailureEvidence> failures, boolean agencyScoped) {
    public record FailureEvidence(String comment, UUID photoId) {}
}
