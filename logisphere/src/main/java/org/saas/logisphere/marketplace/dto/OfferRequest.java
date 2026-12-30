package org.saas.logisphere.marketplace.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Création ou modification d'une offre de service (spec 05 US-COM-02 CA1).
 *
 * @param serviceType    EXPRESS, STANDARD, PICKUP, RELAY, FREIGHT, SPECIALIZED
 * @param transportMode  ROAD, AIR, SEA
 * @param scope          NATIONAL, INTERNATIONAL
 * @param acceptanceMode AUTO ou MANUAL (défaut MANUAL, US-ADM-06)
 * @param version        version lue (verrou optimiste, RG-TR-42) ; obligatoire en modification, ignorée à la création
 */
public record OfferRequest(
        @NotBlank @Size(max = 150) String name,
        @NotBlank String serviceType,
        @NotBlank String transportMode,
        @NotBlank String scope,
        @DecimalMin(value = "0.001") BigDecimal maxWeightKg,
        @DecimalMin(value = "0.01") BigDecimal maxLengthCm,
        boolean homePickup,
        boolean relayDropoff,
        boolean codAllowed,
        @DecimalMin(value = "0") BigDecimal codMaxAmount,
        @Pattern(regexp = "^[A-Z]{3}$") String currency,
        @Min(0) @Max(90) Integer estimatedDaysMin,
        @Min(0) @Max(90) Integer estimatedDaysMax,
        String acceptanceMode,
        @Min(1) @Max(168) Integer responseSlaHours,
        Long version,
        @Min(1) Integer maxDeliveryAttempts) {
    public OfferRequest(String name, String serviceType, String transportMode, String scope, BigDecimal maxWeightKg,
            BigDecimal maxLengthCm, boolean homePickup, boolean relayDropoff, boolean codAllowed, BigDecimal codMaxAmount,
            String currency, Integer estimatedDaysMin, Integer estimatedDaysMax, String acceptanceMode,
            Integer responseSlaHours, Long version) {
        this(name, serviceType, transportMode, scope, maxWeightKg, maxLengthCm, homePickup, relayDropoff, codAllowed,
                codMaxAmount, currency, estimatedDaysMin, estimatedDaysMax, acceptanceMode, responseSlaHours, version, null);
    }
}
