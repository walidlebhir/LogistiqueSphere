package org.saas.logisphere.settlement.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** La commission LogiFlow d'une réservation a été calculée. */
public record CommissionCalculated(UUID commissionId, UUID bookingId, UUID tenantId, BigDecimal commissionAmount, String currency, Instant occurredAt) {
}
