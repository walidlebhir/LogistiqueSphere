package org.saas.logisphere.tracking.dto;
import org.saas.logisphere.shipment.dto.CustomerTrackingSnapshot;
import java.time.Instant;
import java.util.List;
/** The public guest projection contains no booking, parcel, personal or financial identifiers. */
public record GuestShipmentHistory(String trackingNumber, String status, String carrierName, Instant estimatedDeliveryAt,
        List<CustomerShipmentHistory.EventView> events, CustomerTrackingSnapshot.DeliveryProof deliveryProof) {}
