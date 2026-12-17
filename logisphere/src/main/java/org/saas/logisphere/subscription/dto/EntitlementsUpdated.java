package org.saas.logisphere.subscription.dto;

import java.time.Instant;
import java.util.UUID;

/** Une nouvelle version des droits techniques a été appliquée. */
public record EntitlementsUpdated(UUID tenantId, String planCode, int entitlementVersion, Instant occurredAt) {
}
