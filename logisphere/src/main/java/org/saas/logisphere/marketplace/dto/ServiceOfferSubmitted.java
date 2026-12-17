package org.saas.logisphere.marketplace.dto;

import java.time.Instant;
import java.util.UUID;

/** Une offre est soumise à la validation LogiFlow (spec 05 §5). */
public record ServiceOfferSubmitted(UUID serviceOfferId, UUID tenantId, UUID carrierId, String serviceType,
                                    Instant occurredAt) {
}
