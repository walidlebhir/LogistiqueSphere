package org.saas.logisphere.subscription.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.saas.logisphere.subscription.dto.ApplyEntitlements;
import org.saas.logisphere.subscription.dto.EntitlementSyncResult;
import org.saas.logisphere.subscription.dto.EntitlementsRequest;
import org.saas.logisphere.subscription.dto.TenantUsageView;
import org.saas.logisphere.subscription.service.SubscriptionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * API interne appelée par Odoo ({@code /internal/tenants/{tenantId}}, en-tête X-Internal-Api-Key) :
 * réception des droits d'abonnement et lecture de la consommation (spéc. 12 US-LFA-07 et US-LFA-11, spéc. 15 §1).
 */
@Tag(name = "Interne Odoo — abonnement", description = "Droits d'abonnement et consommation (spéc. 12 et 15)")
@SecurityRequirement(name = "internalApiKey")
@RestController
@RequestMapping("/internal/tenants/{tenantId}")
class SubscriptionInternalController {

    private final SubscriptionService subscriptions;

    SubscriptionInternalController(SubscriptionService subscriptions) {
        this.subscriptions = subscriptions;
    }

    @Operation(summary = "Remplacer les droits d'abonnement (US-LFA-07)",
            description = "Plan, fonctionnalités, quotas, dates et grace_until. Idempotent par entitlementVersion : "
                    + "même version → ALREADY_APPLIED, version plus ancienne → STALE_IGNORED (US-SYS-02). "
                    + "404 tenant inconnu, 422 statut ou quota invalide.")
    @PutMapping("/entitlements")
    EntitlementSyncResult replaceEntitlements(@PathVariable UUID tenantId, @Valid @RequestBody EntitlementsRequest request) {
        return subscriptions.applyEntitlements(tenantId, new ApplyEntitlements(request.entitlementVersion(),
                request.odooSubscriptionRef(), request.planCode(), request.status(), request.features(),
                request.quotas(), request.validFrom(), request.validTo(), request.graceUntil()));
    }

    @Operation(summary = "Consommation comparée aux quotas (US-LFA-11)",
            description = "Utilisateurs, véhicules, expéditions du mois, appels API, jetons IA. 404 tenant inconnu.")
    @GetMapping("/usage")
    TenantUsageView usage(@PathVariable UUID tenantId) {
        return subscriptions.usageForOdoo(tenantId);
    }


}
