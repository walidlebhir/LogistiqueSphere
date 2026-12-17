package org.saas.logisphere.marketplace.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.saas.logisphere.marketplace.dto.OfferRequest;
import org.saas.logisphere.marketplace.dto.OfferView;
import org.saas.logisphere.marketplace.service.OfferService;
import org.saas.logisphere.shared.web.CurrentUser;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;
import java.util.UUID;

/**
 * Offres de service du transporteur (spec 05 US-COM-02/03), sous {@code /api/v1/tenants/{tenantId}/offers}.
 * <p>
 * Rôles : ADMIN et SALES du tenant (vérifiés en base par {@link OfferService}) ; offre d'un autre tenant → 404.
 * Les actions de cycle de vie reçoivent la version lue ({@code ?version=}) : 409 si l'offre a changé entre-temps.
 */
@Tag(name = "Offres de service", description = "Offres du transporteur et cycle de validation (spéc. 05)")
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/offers")
class MarketplaceController {

    private final OfferService offers;

    MarketplaceController(OfferService offers) {
        this.offers = offers;
    }

    @Operation(summary = "Lister mes offres", description = "Tous statuts, les plus récentes d'abord. Rôles : ADMIN, SALES.")
    @GetMapping
    List<OfferView> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId) {
        return offers.list(CurrentUser.id(jwt), tenantId);
    }

    @GetMapping("/{offerId}")
    OfferView get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID offerId) {
        return offers.get(CurrentUser.id(jwt), tenantId, offerId);
    }

    @Operation(summary = "Créer une offre (DRAFT)", description = "US-COM-02 CA1/CA2. Tenant actif obligatoire.")
    @PostMapping
    ResponseEntity<OfferView> create(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                                     @Valid @RequestBody OfferRequest request) {
        OfferView created = offers.create(CurrentUser.id(jwt), tenantId, request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.id()).toUri()).body(created);
    }

    @Operation(summary = "Modifier une offre", description = "US-COM-03 CA2 : vaut pour les nouveaux devis. "
            + "Version obligatoire (409 STALE_VERSION). Impossible pendant la validation LogiFlow.")
    @PutMapping("/{offerId}")
    OfferView update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID offerId,
                     @Valid @RequestBody OfferRequest request) {
        return offers.update(CurrentUser.id(jwt), tenantId, offerId, request);
    }

    @Operation(summary = "Soumettre à la validation LogiFlow",
            description = "DRAFT → PENDING_VALIDATION. RG-COM-01 : 422 COVERAGE_ZONE_REQUIRED / RATE_CARD_REQUIRED.")
    @PostMapping("/{offerId}/submit")
    OfferView submit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID offerId,
                     @RequestParam Long version) {
        return offers.submit(CurrentUser.id(jwt), tenantId, offerId, version);
    }

    @Operation(summary = "Suspendre une offre publiée", description = "US-COM-03 CA1 : retirée de la marketplace.")
    @PostMapping("/{offerId}/suspend")
    OfferView suspend(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID offerId,
                      @RequestParam Long version) {
        return offers.suspend(CurrentUser.id(jwt), tenantId, offerId, version);
    }

    @Operation(summary = "Remettre en ligne une offre suspendue")
    @PostMapping("/{offerId}/resume")
    OfferView resume(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID offerId,
                     @RequestParam Long version) {
        return offers.resume(CurrentUser.id(jwt), tenantId, offerId, version);
    }
}
