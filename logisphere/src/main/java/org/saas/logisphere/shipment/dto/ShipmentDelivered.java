package org.saas.logisphere.shipment.dto;

import java.time.Instant;
import java.util.UUID;

/** L'expédition a été livrée avec preuve. */
public record ShipmentDelivered(UUID shipmentId, UUID bookingId, UUID tenantId, Instant occurredAt) {
}
