package org.saas.logisphere.tenant.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.saas.logisphere.tenant.dto.ApproveRequest;
import org.saas.logisphere.tenant.dto.ProvisionRequest;
import org.saas.logisphere.tenant.dto.ProvisionTenant;
import org.saas.logisphere.tenant.dto.RejectRequest;
import org.saas.logisphere.tenant.dto.SuspendRequest;
import org.saas.logisphere.tenant.dto.TenantView;
import org.saas.logisphere.tenant.service.TenantService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * API interne appelée par Odoo uniquement ({@code /internal/tenants}, en-tête X-Internal-Api-Key).
 * Odoo valide ou refuse les inscriptions, provisionne des tenants et pilote suspension, réactivation et clôture
 * (spéc. 12 US-LFA-06 et US-LFA-08, spéc. 15 §1). Toutes les actions sont rejouables : Odoo peut relancer
 * un appel en échec sans créer de doublon.
 */
@Tag(name = "Interne Odoo — tenants", description = "Provisioning et cycle de vie des tenants (spéc. 12 et 15)")
@SecurityRequirement(name = "internalApiKey")
@RestController
@RequestMapping("/internal/tenants")
class TenantInternalController {

    private final TenantService administration;

    TenantInternalController(TenantService administration) {
        this.administration = administration;
    }

    @Operation(summary = "Inscriptions en attente de validation (UNDER_REVIEW)")
    @GetMapping("/pending")
    List<TenantView> pending() {
        return administration.listPendingRegistrations();
    }

    @Operation(summary = "Provisionner un tenant (US-LFA-06)",
            description = "Crée tenant + profil transporteur + invitation de l'administrateur. Idempotent (US-SYS-01) : "
                    + "rejouer la même provisioningKey renvoie 200 avec le même tenant, sans rien créer. "
                    + "409 si la référence Odoo est déjà rattachée à un autre tenant.")
    @PostMapping
    TenantView provision(@Valid @RequestBody ProvisionRequest request) {
        return administration.provision(new ProvisionTenant(request.provisioningKey(), request.odooRef(),
                request.name(), request.adminEmail(), request.adminLocale()));
    }

    @Operation(summary = "Lire un tenant", description = "404 si inconnu.")
    @GetMapping("/{tenantId}")
    TenantView get(@PathVariable UUID tenantId) {
        return administration.getTenantForOdoo(tenantId);
    }

    @Operation(summary = "Valider une inscription faite depuis l'application Business")
    @PostMapping("/{tenantId}/approve")
    TenantView approve(@PathVariable UUID tenantId, @Valid @RequestBody ApproveRequest request) {
        return administration.approve(tenantId, request.odooRef());
    }

    @Operation(summary = "Refuser une inscription (retour en DRAFT avec motif)")
    @PostMapping("/{tenantId}/reject")
    TenantView reject(@PathVariable UUID tenantId, @Valid @RequestBody RejectRequest request) {
        return administration.reject(tenantId, request.reason());
    }

    @Operation(summary = "Suspendre un tenant (US-LFA-08 CA1)",
            description = "Motif : UNPAID, NON_COMPLIANCE, SANCTION, OTHER. Nouvelles réservations bloquées, "
                    + "expéditions en cours maintenues (RG-LFA-05). Rejouable.")
    @PostMapping("/{tenantId}/suspend")
    TenantView suspend(@PathVariable UUID tenantId, @Valid @RequestBody(required = false) SuspendRequest request) {
        return administration.suspend(tenantId, request == null ? null : request.reason());
    }

    @Operation(summary = "Réactiver un tenant suspendu (US-LFA-08 CA2)", description = "Rejouable.")
    @PostMapping({"/{tenantId}/activate", "/{tenantId}/reactivate"})
    TenantView activate(@PathVariable UUID tenantId) {
        return administration.reactivate(tenantId);
    }

    @Operation(summary = "Clôturer un tenant (US-LFA-08 CA3)",
            description = "État final ; aucune donnée n'est supprimée (conservation légale). Rejouable.")
    @PostMapping("/{tenantId}/close")
    TenantView close(@PathVariable UUID tenantId) {
        return administration.close(tenantId);
    }
}
