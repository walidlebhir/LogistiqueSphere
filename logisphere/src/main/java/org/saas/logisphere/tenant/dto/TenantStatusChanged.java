package org.saas.logisphere.tenant.dto;

import java.time.Instant;
import java.util.UUID;

/** Le statut d'un tenant a changé (activation, suspension, clôture). */
public record TenantStatusChanged(UUID tenantId, String previousStatus, String newStatus, Instant occurredAt) {
}
