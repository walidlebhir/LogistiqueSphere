package org.saas.logisphere.pricing.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Ligne de grille tarifaire d'une offre (spec 05 US-COM-04 CA1). Zones nulles = toute origine / destination
 * couverte par le transporteur ; tranche de poids [de, à[ ; {@code weightToKg} nul = sans limite.
 */
public record RateCardRequest(UUID originZoneId,
                              UUID destinationZoneId,
                              @NotNull @DecimalMin("0") BigDecimal weightFromKg,
                              @DecimalMin("0.001") BigDecimal weightToKg,
                              @Pattern(regexp = "^[A-Z]{3}$") String currency,
                              @NotNull @DecimalMin("0") BigDecimal basePrice,
                              @NotNull @DecimalMin("0") BigDecimal pricePerKg,
                              @DecimalMin("0") BigDecimal minimumPrice,
                              @Min(1000) @Max(10000) Integer volumetricDivisor,
                              @Valid Surcharges surcharges,
                              @NotNull LocalDate validFrom,
                              LocalDate validTo) {
}
