package org.saas.logisphere.tenant.dto;

import java.time.Instant;
import java.util.UUID;

/** Le tenant a été provisionné à la demande d'Odoo. */
public record TenantProvisioned(UUID tenantId, String odooRef, String name, Instant occurredAt) {
}
