package org.saas.logisphere.pricing.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Décomposition d'un prix (RG-TR-31 : total = base + suppléments + options + taxes − remises), en devise ISO 4217.
 * Montants arrondis au centime (HALF_EVEN, RG-TR-30).
 */
public record QuoteBreakdown(UUID serviceOfferId, UUID rateCardId, BigDecimal realWeightKg,
                             BigDecimal volumetricWeightKg, BigDecimal chargeableWeightKg, BigDecimal base,
                             BigDecimal surcharges, BigDecimal options, BigDecimal tax, BigDecimal discount,
                             BigDecimal total, String currency, BigDecimal vatRate, List<PriceLine> lines) {
}
