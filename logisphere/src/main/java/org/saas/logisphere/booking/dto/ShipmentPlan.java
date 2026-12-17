package org.saas.logisphere.booking.dto;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Ce que le module shipment doit créer à la confirmation d'une réservation : une expédition au numéro de suivi
 * attribué par la réservation, et son colis.
 */
public record ShipmentPlan(String trackingNumber, UUID senderAddressId, UUID recipientAddressId,
                           boolean international, BigDecimal codAmount, String codCurrency, BigDecimal weightKg,
                           BigDecimal lengthCm, BigDecimal widthCm, BigDecimal heightCm, String contents,
                           BigDecimal declaredValue, String currency, boolean fragile) {
}
