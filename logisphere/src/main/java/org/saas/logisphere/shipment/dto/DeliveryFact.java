package org.saas.logisphere.shipment.dto;
import java.util.UUID;
/** Internal delivery fact, never returned by a controller. */
public record DeliveryFact(UUID shipmentId, UUID parcelId, UUID transportLegId, UUID recipientAddressId,
        String recipientPhone, String trackingNumber) {}
