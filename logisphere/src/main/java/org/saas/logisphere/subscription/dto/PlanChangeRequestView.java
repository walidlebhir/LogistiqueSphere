package org.saas.logisphere.subscription.dto;

import java.time.Instant;
import java.util.UUID;

/** Accusé de la demande de changement de formule (traitée ensuite par le commercial dans Odoo). */
public record PlanChangeRequestView(UUID requestId, UUID tenantId, String currentPlanCode, String requestedPlanCode,
                                    String status, Instant requestedAt) {
}
