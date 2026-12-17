package org.saas.logisphere.tenant.dto;

import java.time.Instant;
import java.util.UUID;

/** Un transporteur s'est inscrit : son tenant attend la validation d'Odoo (UNDER_REVIEW). */
public record TenantRegistered(UUID tenantId, String name, UUID adminUserId, Instant occurredAt) {
}
