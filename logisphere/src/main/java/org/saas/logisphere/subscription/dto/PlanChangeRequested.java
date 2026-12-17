package org.saas.logisphere.subscription.dto;

import java.time.Instant;
import java.util.UUID;

/** Un administrateur transporteur demande une autre formule : écrit dans l'outbox vers Odoo (même transaction). */
public record PlanChangeRequested(UUID requestId, UUID tenantId, UUID requestedByUserId, String currentPlanCode,
                                  String requestedPlanCode, String comment, Instant occurredAt) {
}
