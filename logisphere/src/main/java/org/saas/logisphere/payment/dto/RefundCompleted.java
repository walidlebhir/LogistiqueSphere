package org.saas.logisphere.payment.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Le PSP a confirmé un remboursement. */
public record RefundCompleted(UUID refundId, UUID paymentId, UUID bookingId, BigDecimal amount, String currency, Instant occurredAt) {
}
