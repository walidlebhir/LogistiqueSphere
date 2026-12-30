package org.saas.logisphere.booking.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Ce que le module shipment doit créer à la confirmation d'une réservation : une expédition au numéro de suivi
 * attribué par la réservation, et son colis.
 */
public record ShipmentPlan(String trackingNumber, UUID senderAddressId, UUID recipientAddressId,
                           boolean international, BigDecimal codAmount, String codCurrency, BigDecimal weightKg,
                           BigDecimal lengthCm, BigDecimal widthCm, BigDecimal heightCm, String contents,
                           BigDecimal declaredValue, String currency, boolean fragile, PlanningDetails planning) {

    /** Admissibilité figée, sans déduire le mode de collecte ou de preuve des réservations historiques. */
    public boolean eligibleForPickupPlanning() {
        return planning != null && !international && codAmount == null
                && senderAddressId != null && recipientAddressId != null && weightKg != null && weightKg.signum() > 0
                && "HOME_PICKUP".equals(planning.pickupMode())
                && ("STANDARD".equals(planning.serviceType()) || "EXPRESS".equals(planning.serviceType()))
                && "ROAD".equals(planning.transportMode()) && "NATIONAL".equals(planning.scope())
                && "SIGNATURE".equals(planning.deliveryProofMethod()) && planning.offerId() != null
                && present(planning.offerName()) && present(planning.originCity()) && present(planning.destinationCity())
                && present(planning.originCountry()) && planning.originCountry().equals(planning.destinationCountry());
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank();
    }

    public record PlanningDetails(String pickupMode, Instant pickupSlotStart, Instant pickupSlotEnd, UUID offerId,
                                  String offerName, String serviceType, String transportMode, String scope,
                                  String deliveryProofMethod, String originCity, String originCountry,
                                  String destinationCity, String destinationCountry, Integer maxDeliveryAttempts) {}

}
