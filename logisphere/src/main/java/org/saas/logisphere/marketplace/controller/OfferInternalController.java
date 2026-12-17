package org.saas.logisphere.marketplace.controller;

import jakarta.validation.Valid;
import org.saas.logisphere.marketplace.dto.OfferDecision;
import org.saas.logisphere.marketplace.dto.OfferView;
import org.saas.logisphere.marketplace.service.OfferService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Modération des offres par LogiFlow / Odoo ({@code /internal/offers}, clé d'API interne, spec 12 US-LFA-05). */
@RestController
@RequestMapping("/internal/offers")
class OfferInternalController {

    private final OfferService offers;

    OfferInternalController(OfferService offers) {
        this.offers = offers;
    }

    @GetMapping("/pending")
    List<OfferView> pending() {
        return offers.listPendingValidation();
    }

    @PostMapping("/{offerId}/publish")
    OfferView publish(@PathVariable UUID offerId) {
        return offers.publish(offerId);
    }

    @PostMapping("/{offerId}/reject")
    OfferView reject(@PathVariable UUID offerId, @Valid @RequestBody OfferDecision decision) {
        return offers.reject(offerId, decision.reason());
    }
}
