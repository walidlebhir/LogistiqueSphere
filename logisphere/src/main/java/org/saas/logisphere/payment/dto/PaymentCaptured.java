package org.saas.logisphere.payment.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Le PSP a confirmé la capture du paiement. */
public record PaymentCaptured(UUID paymentId, UUID bookingId, BigDecimal amount, String currency, Instant occurredAt) {
}
