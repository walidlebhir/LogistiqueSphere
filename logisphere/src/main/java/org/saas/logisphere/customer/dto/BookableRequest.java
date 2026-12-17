package org.saas.logisphere.customer.dto;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Demande d'expédition READY prête à être réservée, avec l'adresse d'enlèvement de l'organisation (adresse de
 * facturation, saisie à l'inscription). Échangée avec le module booking ; aucune entité JPA.
 *
 * @param customerId client (membre de l'organisation) à l'origine de la réservation
 */
public record BookableRequest(UUID requestId, UUID organizationId, UUID customerId, String orderReference,
                              String recipientName, String recipientPhone, String addressLine1, String city,
                              String postalCode, String countryCode, BigDecimal weightKg, BigDecimal lengthCm,
                              BigDecimal widthCm, BigDecimal heightCm, String contents, BigDecimal declaredValue,
                              BigDecimal codAmount, String currency, String carrierStrategy, UUID carrierTenantId,
                              SenderAddress sender) {

    /** Adresse d'enlèvement (expéditeur) : identifiant et lieu pour le calcul du prix. */
    public record SenderAddress(UUID addressId, String city, String region, String postalCode, String countryCode) {
    }

    public boolean hasCashOnDelivery() {
        return codAmount != null && codAmount.signum() > 0;
    }
}
