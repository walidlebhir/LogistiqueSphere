package org.saas.logisphere.pricing.dto;

import java.util.UUID;

/**
 * Offre comparée pour un colis et un trajet (US-VIS-01/02, US-B2B-04 CA3) : prix TTC estimé, ou motif
 * d'indisponibilité ({@code price} nul).
 *
 * @param unavailableReason OUT_OF_ZONE, NO_RATE, LIMITS_EXCEEDED, INTERNATIONAL_NOT_OFFERED… ; nul si chiffrée
 */
public record OfferEstimate(UUID offerId, String offerName, UUID carrierId, UUID carrierTenantId, String carrierName,
                            String serviceType, String transportMode, Integer estimatedDaysMin,
                            Integer estimatedDaysMax, boolean homePickup, boolean relayDropoff, boolean codAllowed,
                            boolean autoAccept, QuoteBreakdown price, String unavailableReason) {

    public boolean available() {
        return price != null;
    }
}
