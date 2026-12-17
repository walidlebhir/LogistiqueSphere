package org.saas.logisphere.carrier.dto;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record NewCoverageZone(String name, String countryCode, String region, String city, List<String> postalCodes,
                       boolean excluded) {
}
