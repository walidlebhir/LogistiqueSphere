package org.saas.logisphere.pricing.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.saas.logisphere.pricing.dto.QuoteBreakdown;
import org.saas.logisphere.pricing.dto.RateCardRequest;
import org.saas.logisphere.pricing.dto.RateCardView;
import org.saas.logisphere.pricing.dto.SimulationRequest;
import org.saas.logisphere.pricing.service.RateCardService;
import org.saas.logisphere.shared.web.CurrentUser;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Grilles tarifaires et simulateur du commercial (spec 05 US-COM-04/06), sous
 * {@code /api/v1/tenants/{tenantId}/offers/{offerId}}. Rôles : ADMIN, SALES. Données privées : jamais publiques.
 */
@Tag(name = "Tarification", description = "Grilles tarifaires datées et simulateur de devis (spéc. 05)")
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/offers/{offerId}")
class PricingController {

    private final RateCardService rateCards;

    PricingController(RateCardService rateCards) {
        this.rateCards = rateCards;
    }

    @Operation(summary = "Grilles d'une offre", description = "Toutes les lignes, avec leur état ACTIVE / SCHEDULED / EXPIRED.")
    @GetMapping("/rate-cards")
    List<RateCardView> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                            @PathVariable UUID offerId) {
        return rateCards.list(CurrentUser.id(jwt), tenantId, offerId);
    }

    @Operation(summary = "Ajouter une ligne de grille",
            description = "US-COM-04 : tranches sans chevauchement (422 RATE_CARD_OVERLAP), RG-COM-02/03. "
                    + "US-COM-06 : même tranche avec date d'effet future → l'ancienne se termine la veille.")
    @PostMapping("/rate-cards")
    @ResponseStatus(HttpStatus.CREATED)
    RateCardView create(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID offerId,
                        @Valid @RequestBody RateCardRequest request) {
        return rateCards.create(CurrentUser.id(jwt), tenantId, offerId, request);
    }

    @Operation(summary = "Terminer une ligne de grille", description = "Dernier jour d'application (aujourd'hui par défaut).")
    @PostMapping("/rate-cards/{cardId}/close")
    RateCardView close(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID offerId,
                       @PathVariable UUID cardId,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate lastDay) {
        return rateCards.close(CurrentUser.id(jwt), tenantId, cardId, lastDay);
    }

    @Operation(summary = "Supprimer une ligne pas encore en vigueur", description = "409 RATE_CARD_IN_USE sinon.")
    @DeleteMapping("/rate-cards/{cardId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID offerId,
                @PathVariable UUID cardId) {
        rateCards.delete(CurrentUser.id(jwt), tenantId, cardId);
    }

    @Operation(summary = "Simulateur de devis", description = "US-COM-04 CA4 : devis exact d'un client, non enregistré.")
    @PostMapping("/simulate")
    QuoteBreakdown simulate(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID offerId,
                            @Valid @RequestBody SimulationRequest request) {
        return rateCards.simulate(CurrentUser.id(jwt), tenantId, offerId, request);
    }
}
