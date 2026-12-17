package org.saas.logisphere.pricing.infrastructure.entity;

import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Money;

import java.util.Objects;

/**
 * Décomposition du prix d'un devis : total = base + suppléments + options + taxes - remises.
 * Toutes les composantes sont dans la même devise.
 */
public record QuoteAmounts(Money base, Money surcharges, Money options, Money tax, Money discount) {

    public QuoteAmounts {
        Objects.requireNonNull(base, "base");
        Objects.requireNonNull(surcharges, "surcharges");
        Objects.requireNonNull(options, "options");
        Objects.requireNonNull(tax, "tax");
        Objects.requireNonNull(discount, "discount");
        for (Money part : new Money[]{base, surcharges, options, tax, discount}) {
            if (part.isNegative()) {
                throw new DomainException("Composante de prix négative : " + part);
            }
        }
        // Les champs ne sont pas encore affectés dans un constructeur compact : calcul sur les paramètres.
        if (base.add(surcharges).add(options).add(tax).subtract(discount).isNegative()) {
            throw new DomainException("Total de devis négatif");
        }
    }

    public Money total() {
        return base.add(surcharges).add(options).add(tax).subtract(discount);
    }

    public String currency() {
        return base.currency();
    }
}
