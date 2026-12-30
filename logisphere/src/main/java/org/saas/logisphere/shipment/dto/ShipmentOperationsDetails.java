package org.saas.logisphere.shipment.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Shipment-owned read model. The private POD pointer is used only to resolve the authorized document. */
public record ShipmentOperationsDetails(ShipmentOperationsSummary shipment, List<ParcelView> parcels,
        List<SegmentView> segments, DeliveryProofRef deliveryProof) {
    public record ParcelView(UUID id, String barcode, String status) {}
    public record SegmentView(UUID id, int sequence, String transportMode, String status,
            Instant plannedDeparture, Instant plannedArrival, Instant actualDeparture, Instant actualArrival) {}
    public record DeliveryProofRef(UUID missionId, UUID signatureId) {}
}
