package org.saas.logisphere.pricing.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Ligne de grille tarifaire (données privées du transporteur, RG-TR-11 : jamais exposée au public).
 *
 * @param state ACTIVE (valide aujourd'hui), SCHEDULED (valide plus tard) ou EXPIRED
 */
public record RateCardView(UUID id, UUID serviceOfferId, UUID originZoneId, UUID destinationZoneId,
                           BigDecimal weightFromKg, BigDecimal weightToKg, String currency, BigDecimal basePrice,
                           BigDecimal pricePerKg, BigDecimal minimumPrice, Integer volumetricDivisor,
                           Surcharges surcharges, LocalDate validFrom, LocalDate validTo, String state) {
}
