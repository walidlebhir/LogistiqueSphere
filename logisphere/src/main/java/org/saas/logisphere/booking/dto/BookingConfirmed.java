package org.saas.logisphere.booking.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Le transporteur a confirmé la réservation (manuellement ou par acceptation automatique).
 *
 * @param shipment expédition à créer (numéro de suivi, adresses, colis) ; nulle si la réservation n'en porte pas
 */
public record BookingConfirmed(UUID bookingId, UUID tenantId, UUID customerId, BigDecimal totalAmount, String currency,
                               Instant occurredAt, ShipmentPlan shipment) {
}
