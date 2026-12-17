package org.saas.logisphere.marketplace.dto;

import java.time.Instant;
import java.util.UUID;

/** Une offre de service est publiée sur la marketplace. */
public record ServiceOfferPublished(UUID serviceOfferId, UUID tenantId, UUID carrierId, Instant occurredAt) {
}
