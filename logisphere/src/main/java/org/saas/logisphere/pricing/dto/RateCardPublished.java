package org.saas.logisphere.pricing.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Une ligne de grille tarifaire a été créée (spec 05 §5). */
public record RateCardPublished(UUID rateCardId, UUID tenantId, UUID serviceOfferId, LocalDate validFrom,
                                Instant occurredAt) {
}
