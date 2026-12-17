package org.saas.logisphere.carrier.dto;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record UpdateProfile(String displayName, String description, String logoUrl, String publicEmail,
                     String publicPhone, List<OpeningSlot> openingHours, String terms) {
}
