package org.saas.logisphere.shipment.dto;
import java.util.UUID;
public record DeliveryFailureInfo(UUID shipmentId, String trackingNumber, int maxAttempts) {}
