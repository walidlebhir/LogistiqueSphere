package org.saas.logisphere.marketplace.dto;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Conditions d'une offre utiles aux modules pricing et booking (limites, options, acceptation).
 * Aucune donnée privée du transporteur au-delà de l'offre elle-même.
 */
public record OfferTerms(UUID id, UUID tenantId, UUID carrierId, String carrierName, String name,
                         String serviceType, String transportMode, String scope, BigDecimal maxWeightKg,
                         BigDecimal maxLengthCm, boolean homePickup, boolean relayDropoff, boolean codAllowed,
                         BigDecimal codMaxAmount, String currency, Integer estimatedDaysMin, Integer estimatedDaysMax,
                         boolean autoAccept, int responseSlaHours, boolean published, Integer maxDeliveryAttempts) {
    public OfferTerms(UUID id, UUID tenantId, UUID carrierId, String carrierName, String name, String serviceType,
            String transportMode, String scope, BigDecimal maxWeightKg, BigDecimal maxLengthCm, boolean homePickup,
            boolean relayDropoff, boolean codAllowed, BigDecimal codMaxAmount, String currency, Integer estimatedDaysMin,
            Integer estimatedDaysMax, boolean autoAccept, int responseSlaHours, boolean published) {
        this(id, tenantId, carrierId, carrierName, name, serviceType, transportMode, scope, maxWeightKg, maxLengthCm,
                homePickup, relayDropoff, codAllowed, codMaxAmount, currency, estimatedDaysMin, estimatedDaysMax,
                autoAccept, responseSlaHours, published, null);
    }


    /** Limites physiques de l'offre pour un colis (poids réel et plus grand côté). */
    public boolean accepts(BigDecimal weightKg, BigDecimal longestSideCm) {
        boolean weightOk = maxWeightKg == null || weightKg.compareTo(maxWeightKg) <= 0;
        boolean lengthOk = maxLengthCm == null || longestSideCm == null || longestSideCm.compareTo(maxLengthCm) <= 0;
        return weightOk && lengthOk;
    }
}
