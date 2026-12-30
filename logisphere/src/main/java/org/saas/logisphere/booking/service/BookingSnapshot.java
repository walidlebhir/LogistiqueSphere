package org.saas.logisphere.booking.service;

import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;

/**
 * Snapshot JSON d'une réservation B2B (colonne {@code parcel_snapshot}) : demande d'origine, offre et transporteur
 * choisis, trajet et colis. Il permet d'afficher les listes sans aucune requête vers les autres modules (pas de N+1)
 * et garde l'état connu au moment de la réservation (RG-TR-33).
 */
record BookingSnapshot(String orderReference, String carrierName, String offerName, String serviceType,
                       Integer estimatedDaysMin, Integer estimatedDaysMax, String originCity, String originCountry,
                       String destinationCity, String destinationPostalCode, String destinationCountry,
                       String recipientName, BigDecimal weightKg, BigDecimal lengthCm, BigDecimal widthCm,
                       BigDecimal heightCm, String contents, BigDecimal declaredValue, String currency,
                       boolean insured, String transportMode, String scope, String deliveryProofMethod, Integer maxDeliveryAttempts) {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final BookingSnapshot EMPTY = new BookingSnapshot(null, null, null, null, null, null, null, null,
            null, null, null, null, null, null, null, null, null, null, null, false, null, null, null, null);

    String toJson() {
        return JSON.writeValueAsString(this);
    }

    static BookingSnapshot read(String json) {
        return json == null || json.isBlank() ? EMPTY : JSON.readValue(json, BookingSnapshot.class);
    }

    boolean international() {
        return originCountry != null && destinationCountry != null && !originCountry.equals(destinationCountry);
    }
}
