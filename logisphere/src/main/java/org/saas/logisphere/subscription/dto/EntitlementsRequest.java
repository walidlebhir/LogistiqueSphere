package org.saas.logisphere.subscription.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.Map;

/**
 * Corps de {@code PUT /internal/tenants/{tenantId}/entitlements} envoyé par Odoo (spéc. 12 US-LFA-07).
 * Remplace entièrement les droits techniques du tenant par une nouvelle version.
 *
 * @param entitlementVersion  version croissante gérée par Odoo ; une version ≤ à la version appliquée est ignorée
 * @param odooSubscriptionRef référence de l'abonnement dans Odoo (ex. « SUB/2026/0001 »)
 * @param planCode            code du plan (STARTER, PRO, ENTERPRISE…)
 * @param status              statut commercial : TRIAL, ACTIVE, PAST_DUE, SUSPENDED, CANCELLED
 * @param features            fonctionnalités activées, ex. {"international": true, "ai_assistant": false}
 * @param quotas              limites : users, vehicles, shipments_monthly, api_calls, ai_tokens ({@code null} = illimité)
 * @param validFrom           début de validité (UTC)
 * @param validTo             fin de validité (UTC), {@code null} = sans fin
 * @param graceUntil          fin du délai de grâce en cas d'impayé (RG-TR-43), {@code null} = aucun
 */
public record EntitlementsRequest(
        @NotNull @Positive Integer entitlementVersion,
        @Size(max = 50) String odooSubscriptionRef,
        @NotBlank @Size(max = 30) @Pattern(regexp = "[A-Z0-9_]+") String planCode,
        @NotBlank @Pattern(regexp = "TRIAL|ACTIVE|PAST_DUE|SUSPENDED|CANCELLED") String status,
        Map<@NotBlank @Size(max = 50) String, @NotNull Boolean> features,
        Map<@NotBlank @Size(max = 50) String, @PositiveOrZero Long> quotas,
        @NotNull Instant validFrom,
        Instant validTo,
        Instant graceUntil) {
}
