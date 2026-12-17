package org.saas.logisphere.pricing.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Colis à chiffrer : poids réel, dimensions (facultatives), options.
 *
 * @param insured       assurance ad valorem demandée (option, % de la valeur déclarée)
 * @param pickupDate    date de collecte prévue (supplément samedi) ; nulle = date du devis
 */
public record ParcelSpec(BigDecimal weightKg, BigDecimal lengthCm, BigDecimal widthCm, BigDecimal heightCm,
                         boolean fragile, BigDecimal declaredValue, boolean insured, LocalDate pickupDate) {

    public ParcelSpec {
        Objects.requireNonNull(weightKg, "weightKg");
    }

    /** Plus grand côté du colis, ou nul si aucune dimension n'est connue. */
    public BigDecimal longestSideCm() {
        return Stream.of(lengthCm, widthCm, heightCm).filter(Objects::nonNull).max(BigDecimal::compareTo).orElse(null);
    }
}
