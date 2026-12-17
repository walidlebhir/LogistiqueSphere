package org.saas.logisphere.carrier.dto;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record CarrierRegistration(UUID userId, UUID tenantId, UUID carrierId, String tenantStatus) {
}
