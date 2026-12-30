package org.saas.logisphere.marketplace.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Offre de service vue par son transporteur (écran « Mes offres »), tous statuts. */
public record OfferView(UUID id, UUID carrierId, String name, String serviceType, String transportMode, String scope,
                        BigDecimal maxWeightKg, BigDecimal maxLengthCm, boolean homePickup, boolean relayDropoff,
                        boolean codAllowed, BigDecimal codMaxAmount, String currency, Integer estimatedDaysMin,
                        Integer estimatedDaysMax, String acceptanceMode, int responseSlaHours, String status,
                        String rejectionReason, Instant updatedAt, Long version, Integer maxDeliveryAttempts) {
}
