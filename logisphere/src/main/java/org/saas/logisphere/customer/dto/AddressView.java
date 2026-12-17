package org.saas.logisphere.customer.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record AddressView(UUID id, String label, String contactName, String contactPhone, String line1, String line2,
                   String city, String region, String postalCode, String countryCode, BigDecimal latitude,
                   BigDecimal longitude, boolean favorite) {
}
