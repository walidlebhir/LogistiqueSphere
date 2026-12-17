package org.saas.logisphere.shared.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.math.BigDecimal;

/**
 * Position WGS84. Stockée en latitude/longitude NUMERIC(9,6) tant que PostGIS
 * n'est pas activé (migration GEOGRAPHY(Point,4326) prévue ultérieurement).
 */
@Embeddable
public record GeoPoint(
        @Column(name = "latitude", precision = 9, scale = 6) BigDecimal latitude,
        @Column(name = "longitude", precision = 9, scale = 6) BigDecimal longitude) {

    public GeoPoint {
        if (latitude != null && (latitude.abs().compareTo(BigDecimal.valueOf(90)) > 0)) {
            throw new DomainException("Latitude hors limites : " + latitude);
        }
        if (longitude != null && (longitude.abs().compareTo(BigDecimal.valueOf(180)) > 0)) {
            throw new DomainException("Longitude hors limites : " + longitude);
        }
    }
}
