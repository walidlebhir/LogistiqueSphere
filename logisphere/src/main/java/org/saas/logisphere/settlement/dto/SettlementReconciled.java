package org.saas.logisphere.settlement.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Un reversement a été payé et rapproché. */
public record SettlementReconciled(UUID settlementId, UUID tenantId, BigDecimal netAmount, String currency, Instant occurredAt) {
}
