package org.saas.logisphere.pricing.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Un devis a été accepté ; son contenu est figé. */
public record QuoteAccepted(UUID quoteId, UUID tenantId, UUID customerId, BigDecimal totalAmount, String currency, Instant occurredAt) {
}
