package org.saas.logisphere.marketplace.dto;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Offre de service publiée (statut PUBLISHED uniquement), telle qu'affichée au client. Le prix n'y figure pas :
 * il dépend des grilles tarifaires et du colis (module pricing, devis à la réservation).
 */
public record PublicOffer(UUID id, String name, String serviceType, String transportMode, String scope,
                          BigDecimal maxWeightKg, BigDecimal maxLengthCm, boolean homePickup, boolean relayDropoff,
                          boolean codAllowed, Integer estimatedDaysMin, Integer estimatedDaysMax) {
}
