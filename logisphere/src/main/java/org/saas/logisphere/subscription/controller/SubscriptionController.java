package org.saas.logisphere.subscription.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.saas.logisphere.shared.web.CurrentUser;
import jakarta.validation.Valid;
import org.saas.logisphere.subscription.dto.PlanChangeRequest;
import org.saas.logisphere.subscription.dto.PlanChangeRequestView;
import org.saas.logisphere.subscription.dto.QuotaUsageView;
import org.saas.logisphere.subscription.service.SubscriptionService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Abonnement du transporteur, sous {@code /api/v1/tenants/{tenantId}/subscription}. */
@Tag(name = "Abonnement", description = "Quotas et consommation (US-ADM-07)")
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/subscription")
class SubscriptionController {

    private final SubscriptionService subscriptions;

    SubscriptionController(SubscriptionService subscriptions) {
        this.subscriptions = subscriptions;
    }

    @Operation(summary = "Demander un changement de formule",
            description = "Transmis au commercial dans Odoo (asynchrone). Rôle : ADMIN ; compte actif uniquement.")
    @PostMapping("/change-requests")
    @ResponseStatus(HttpStatus.ACCEPTED)
    PlanChangeRequestView requestChange(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                                        @Valid @RequestBody PlanChangeRequest request) {
        return subscriptions.requestPlanChange(CurrentUser.id(jwt), tenantId, request);
    }

    @Operation(summary = "Consommation des quotas", description = "Jauges USERS, VEHICLES, SHIPMENTS… Rôles : ADMIN, ACCOUNTANT.")
    @GetMapping("/usage")
    List<QuotaUsageView> usage(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId) {
        return subscriptions.usage(CurrentUser.id(jwt), tenantId);
    }
}
