package org.saas.logisphere.booking.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Réservation vue par le client (espace pro) : référence, transporteur, prix figé, statut, numéro de suivi. */
public record BookingView(UUID id, String reference, String status, String channel, UUID shipmentRequestId,
                          String orderReference, UUID tenantId, String carrierName, UUID offerId, String offerName,
                          String pickupMode, Instant pickupSlotStart, Instant pickupSlotEnd, String originCity,
                          String destinationCity, String recipientName, BigDecimal weightKg, BigDecimal totalAmount,
                          String currency, BigDecimal codAmount, String paymentMode, String trackingNumber,
                          String rejectionReason, Instant acceptanceDueAt, Instant createdAt, Instant confirmedAt,
                          Long version) {
}
