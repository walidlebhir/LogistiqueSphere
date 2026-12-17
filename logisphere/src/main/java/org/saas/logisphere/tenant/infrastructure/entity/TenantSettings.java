package org.saas.logisphere.tenant.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.IsoCodes;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Objects;
import java.util.Set;

/**
 * Paramètres de l'entreprise transporteur, modifiables par son ADMIN.
 *
 * @param defaultCurrency    devise ISO 4217 des tarifs et factures
 * @param timezone           fuseau IANA utilisé pour les créneaux et rapports
 * @param defaultLocale      langue des documents et notifications (fr, ar, en)
 * @param autoAcceptBookings vrai : une réservation payée est confirmée sans action manuelle
 */
@Embeddable
public record TenantSettings(
        @Column(name = "default_currency", nullable = false, length = 3) String defaultCurrency,
        @Column(name = "timezone", nullable = false, length = 50) String timezone,
        @Column(name = "default_locale", nullable = false, length = 10) String defaultLocale,
        @Column(name = "auto_accept_bookings", nullable = false) boolean autoAcceptBookings) {

    private static final Set<String> LOCALES = Set.of("fr", "ar", "en");

    public TenantSettings {
        defaultCurrency = IsoCodes.requireCurrency(defaultCurrency);
        Objects.requireNonNull(timezone, "timezone");
        try {
            ZoneId.of(timezone);
        } catch (DateTimeException e) {
            throw new DomainException("Fuseau horaire inconnu : " + timezone);
        }
        if (defaultLocale == null || !LOCALES.contains(defaultLocale)) {
            throw new DomainException("Langue non prise en charge : " + defaultLocale);
        }
    }

    public static TenantSettings defaults() {
        return new TenantSettings("MAD", "Africa/Casablanca", "fr", false);
    }
}
