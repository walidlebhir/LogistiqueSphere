package org.saas.logisphere.tracking.dto;

import org.saas.logisphere.dispatch.dto.MissionView;
import org.saas.logisphere.document.dto.PickupProofView;
import org.saas.logisphere.shipment.dto.ShipmentOperationsSummary;
import org.saas.logisphere.shipment.dto.ShipmentOperationsDetails.ParcelView;
import org.saas.logisphere.shipment.dto.ShipmentOperationsDetails.SegmentView;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Explicit allowlist: no raw event payload, GPS, guest token, storage URL or personal contact details. */
public record OperationalShipmentHistory(ShipmentOperationsSummary shipment, List<ParcelView> parcels,
        List<SegmentView> segments, List<MissionView> missions, List<EventView> events) {
    public record EventView(UUID id, String type, String source, Instant occurredAt, Instant receivedAt,
            UUID missionId, UUID parcelId, UUID transportLegId, UUID actorEmployeeId, String actorName,
            String condition, String reason, String comment, List<PickupProofView> proofs) {}
}
