package org.saas.logisphere.carrier.dto;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record Address(String line1, String line2, String city, String region, String postalCode, String countryCode,
               BigDecimal latitude, BigDecimal longitude) {
}
