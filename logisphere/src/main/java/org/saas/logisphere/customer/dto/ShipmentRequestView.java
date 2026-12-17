package org.saas.logisphere.customer.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Demande d'expédition B2B telle que vue par l'organisation (montants en chaîne décimale + devise). */
public record ShipmentRequestView(UUID id, UUID batchId, String source, String orderReference, String recipientName,
                                  String recipientPhone, String addressLine1, String city, String postalCode,
                                  String countryCode, BigDecimal weightKg, BigDecimal lengthCm, BigDecimal widthCm,
                                  BigDecimal heightCm, String contents, BigDecimal declaredValue,
                                  BigDecimal codAmount, String currency, String carrierStrategy,
                                  UUID carrierTenantId, String status, UUID bookingId, Instant createdAt,
                                  Long version) {
}
