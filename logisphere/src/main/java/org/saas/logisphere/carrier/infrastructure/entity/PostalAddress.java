package org.saas.logisphere.carrier.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import org.saas.logisphere.shared.domain.IsoCodes;

import java.math.BigDecimal;
import java.util.Objects;

/** Adresse d'un site du transporteur (agence, hub), intégrée à la ligne du site. */
@Embeddable
public record PostalAddress(
        @Column(name = "line1", nullable = false, length = 255) String line1,
        @Column(name = "line2", length = 255) String line2,
        @Column(name = "city", nullable = false, length = 100) String city,
        @Column(name = "region", length = 100) String region,
        @Column(name = "postal_code", length = 20) String postalCode,
        @Column(name = "country_code", nullable = false, length = 2) String countryCode,
        @Column(name = "latitude", precision = 9, scale = 6) BigDecimal latitude,
        @Column(name = "longitude", precision = 9, scale = 6) BigDecimal longitude) {

    public PostalAddress {
        Objects.requireNonNull(line1, "line1");
        Objects.requireNonNull(city, "city");
        countryCode = IsoCodes.requireCountry(countryCode);
    }
}
