package org.saas.logisphere.review.dto;

import java.time.Instant;
import java.util.UUID;

/** Un avis a été approuvé par la modération. */
public record ReviewPublished(UUID reviewId, UUID carrierId, int rating, Instant occurredAt) {
}
