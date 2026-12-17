package org.saas.logisphere.subscription.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Demande de changement de formule faite par l'administrateur du transporteur (US-ADM-07). Odoo reste
 * décisionnaire : la demande est transmise au commercial, les nouveaux droits reviennent par
 * {@code PUT /internal/tenants/{id}/entitlements}.
 */
public record PlanChangeRequest(
        @NotBlank @Size(max = 30) @Pattern(regexp = "[A-Za-z0-9_-]+") String requestedPlanCode,
        @Size(max = 1000) String comment) {
}
