package org.saas.logisphere.carrier.dto;

import java.time.Instant;
import java.util.UUID;

/** Le profil marketplace du transporteur est publié. */
public record CarrierPublished(UUID carrierId, UUID tenantId, Instant occurredAt) {
}
