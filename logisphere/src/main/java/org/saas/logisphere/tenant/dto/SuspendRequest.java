package org.saas.logisphere.tenant.dto;

import jakarta.validation.constraints.Pattern;

/**
 * Corps (facultatif) de {@code POST /internal/tenants/{id}/suspend}.
 *
 * @param reason motif décidé dans Odoo : UNPAID (impayé), NON_COMPLIANCE (non-conformité), SANCTION ou OTHER
 */
public record SuspendRequest(@Pattern(regexp = "UNPAID|NON_COMPLIANCE|SANCTION|OTHER") String reason) {
}
