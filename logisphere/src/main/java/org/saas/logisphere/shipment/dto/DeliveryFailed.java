package org.saas.logisphere.shipment.dto;

import java.time.Instant;
import java.util.UUID;

/** Une tentative de livraison a échoué. */
public record DeliveryFailed(UUID shipmentId, UUID tenantId, String reason, Instant occurredAt) {
}
