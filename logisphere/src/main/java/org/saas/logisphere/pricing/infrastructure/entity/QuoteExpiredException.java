package org.saas.logisphere.pricing.infrastructure.entity;

import org.saas.logisphere.shared.domain.DomainException;

import java.util.UUID;

/** Un devis expiré ne peut pas être réservé. */
public class QuoteExpiredException extends DomainException {

    public QuoteExpiredException(UUID quoteId) {
        super("Devis expiré : " + quoteId);
    }
}
