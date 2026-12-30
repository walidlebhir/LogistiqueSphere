package org.saas.logisphere.tracking.dto;
import org.saas.logisphere.shipment.dto.CustomerTrackingSnapshot;
import java.time.Instant;
import java.util.List;
/** Explicit minimized schema; never serialize TrackingEvent or the dispatcher view. */
public record CustomerShipmentHistory(String trackingNumber, String status, String carrierName, Instant estimatedDeliveryAt,
        List<CustomerTrackingSnapshot.ParcelView> parcels, List<EventView> events,
        CustomerTrackingSnapshot.DeliveryProof deliveryProof) {
    public record EventView(String type, Instant occurredAt, String city) {}
}
