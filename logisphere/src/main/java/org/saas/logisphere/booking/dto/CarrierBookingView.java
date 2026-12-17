package org.saas.logisphere.booking.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Demande de réservation vue par le transporteur (spec 05 US-COM-08 CA2) : colis, trajet, créneau, instructions,
 * montant ; triée par échéance de réponse. Pas de téléphone du destinataire avant confirmation.
 */
public record CarrierBookingView(UUID id, String reference, String status, String channel, UUID offerId,
                                 String offerName, String pickupMode, Instant pickupSlotStart, Instant pickupSlotEnd,
                                 String instructions, String originCity, String destinationCity,
                                 String destinationPostalCode, String recipientName, BigDecimal weightKg,
                                 BigDecimal lengthCm, BigDecimal widthCm, BigDecimal heightCm, String contents,
                                 BigDecimal declaredValue, BigDecimal totalAmount, String currency,
                                 BigDecimal codAmount, String paymentMode, String trackingNumber,
                                 String rejectionReason, Instant acceptanceDueAt, Instant createdAt,
                                 Instant confirmedAt, Long version) {
}
