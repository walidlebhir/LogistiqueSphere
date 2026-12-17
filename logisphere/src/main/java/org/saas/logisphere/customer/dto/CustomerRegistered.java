package org.saas.logisphere.customer.dto;

import java.time.Instant;
import java.util.UUID;

/** Un profil client marketplace a été créé. */
public record CustomerRegistered(UUID customerId, UUID userId, String type, Instant occurredAt) {
}
