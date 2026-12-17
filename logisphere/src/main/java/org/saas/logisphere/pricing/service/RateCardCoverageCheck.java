package org.saas.logisphere.pricing.service;

import org.saas.logisphere.marketplace.service.OfferPricingCheck;
import org.saas.logisphere.pricing.infrastructure.repository.RateCardRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.UUID;

/** RG-COM-01, côté pricing : une offre soumise doit avoir une grille valide aujourd'hui ou plus tard. */
@Component
class RateCardCoverageCheck implements OfferPricingCheck {

    private final RateCardRepository cards;

    RateCardCoverageCheck(RateCardRepository cards) {
        this.cards = cards;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasCurrentOrFutureRateCard(UUID tenantId, UUID serviceOfferId, LocalDate today) {
        return cards.existsCurrentOrFuture(tenantId, serviceOfferId, today);
    }
}
