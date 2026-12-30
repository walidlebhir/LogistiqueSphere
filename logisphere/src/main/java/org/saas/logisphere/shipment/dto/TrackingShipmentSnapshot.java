package org.saas.logisphere.shipment.dto;
import java.time.Instant;
import java.util.UUID;
/** Internal projection for filtered tracking reads (no private contact or document metadata). */
public record TrackingShipmentSnapshot(UUID id, String trackingNumber, String status, String originCity,
        String destinationCity, Instant estimatedDeliveryAt) {}
