package org.saas.logisphere.tenant.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record UpdateSettings(String defaultCurrency, String timezone, String defaultLocale, boolean autoAcceptBookings) {
}
