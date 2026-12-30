package org.saas.logisphere.shipment.dto;
import java.time.Instant;
import java.util.List;
/** Internal customer projection, created only after booking ownership has been checked. */
public record CustomerTrackingSnapshot(TrackingShipmentSnapshot shipment, String carrierName,
        List<ParcelView> parcels, DeliveryProof deliveryProof) {
    public record ParcelView(String barcode, String status) {}
    public record DeliveryProof(String method, Instant deliveredAt) {}
}
