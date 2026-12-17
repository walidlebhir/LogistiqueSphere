package org.saas.logisphere.shared.domain;

import java.util.Currency;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/** Validation des codes ISO 4217 (devise) et ISO 3166-1 alpha-2 (pays). */
public final class IsoCodes {

    private static final Set<String> COUNTRIES = Set.of(Locale.getISOCountries());

    private IsoCodes() {
    }

    public static String requireCurrency(String code) {
        Objects.requireNonNull(code, "currency");
        try {
            return Currency.getInstance(code.toUpperCase(Locale.ROOT)).getCurrencyCode();
        } catch (IllegalArgumentException e) {
            throw new DomainException("Devise ISO 4217 inconnue : " + code);
        }
    }

    public static String requireCountry(String code) {
        Objects.requireNonNull(code, "countryCode");
        String upper = code.toUpperCase(Locale.ROOT);
        if (!COUNTRIES.contains(upper)) {
            throw new DomainException("Code pays ISO 3166 inconnu : " + code);
        }
        return upper;
    }
}
