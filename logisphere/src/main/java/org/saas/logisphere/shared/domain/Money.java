package org.saas.logisphere.shared.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Montant décimal avec devise explicite. Stocké en NUMERIC(14,2) : deux décimales maximum.
 * Les opérations refusent de mélanger les devises.
 */
public record Money(BigDecimal amount, String currency) {

    public static final int SCALE = 2;

    public Money {
        Objects.requireNonNull(amount, "amount");
        currency = IsoCodes.requireCurrency(currency);
        if (amount.scale() > SCALE && amount.stripTrailingZeros().scale() > SCALE) {
            throw new DomainException("Montant avec plus de " + SCALE + " décimales : " + amount);
        }
        amount = amount.setScale(SCALE, RoundingMode.UNNECESSARY);
    }

    public static Money of(String amount, String currency) {
        return new Money(new BigDecimal(amount), currency);
    }

    public static Money zero(String currency) {
        return new Money(BigDecimal.ZERO, currency);
    }

    public Money add(Money other) {
        requireSameCurrency(other);
        return new Money(amount.add(other.amount), currency);
    }

    public Money subtract(Money other) {
        requireSameCurrency(other);
        return new Money(amount.subtract(other.amount), currency);
    }

    /** Pourcentage arrondi au centime (arrondi bancaire HALF_EVEN). */
    public Money percentage(BigDecimal ratePercent) {
        BigDecimal value = amount.multiply(ratePercent).divide(BigDecimal.valueOf(100), SCALE, RoundingMode.HALF_EVEN);
        return new Money(value, currency);
    }

    public boolean isNegative() {
        return amount.signum() < 0;
    }

    public boolean isGreaterThan(Money other) {
        requireSameCurrency(other);
        return amount.compareTo(other.amount) > 0;
    }

    private void requireSameCurrency(Money other) {
        if (!currency.equals(other.currency)) {
            throw new DomainException("Devises différentes : " + currency + " / " + other.currency);
        }
    }
}
