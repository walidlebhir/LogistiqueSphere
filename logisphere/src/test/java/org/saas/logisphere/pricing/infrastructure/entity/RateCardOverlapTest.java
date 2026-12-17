package org.saas.logisphere.pricing.infrastructure.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.shared.domain.Money;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Détection des chevauchements de tranches et de périodes (spec 05 US-COM-04 CA2, US-COM-06). */
class RateCardOverlapTest {

    private static final LocalDate JAN = LocalDate.of(2027, 1, 1);

    private static RateCard card(String from, String to, LocalDate validFrom, LocalDate validTo) {
        return RateCard.define(UUID.randomUUID(), UUID.randomUUID(), null, null, new BigDecimal(from),
                to == null ? null : new BigDecimal(to), Money.of("20", "MAD"), Money.of("2", "MAD"), null, null, null,
                validFrom, validTo);
    }

    @Test
    @DisplayName("Tranches [de, à[ : contiguës = pas de chevauchement ; incluses ou sans fin = chevauchement")
    void weightOverlap() {
        RateCard c = card("0", "5", JAN, null);
        assertThat(c.overlapsWeight(new BigDecimal("5"), new BigDecimal("10"))).isFalse();
        assertThat(c.overlapsWeight(new BigDecimal("4.999"), new BigDecimal("10"))).isTrue();
        assertThat(c.overlapsWeight(new BigDecimal("2"), null)).isTrue();
        assertThat(card("10", null, JAN, null).overlapsWeight(new BigDecimal("0"), new BigDecimal("10"))).isFalse();
    }

    @Test
    @DisplayName("Périodes [début, fin] inclusives ; fin nulle = sans limite")
    void periodOverlap() {
        RateCard c = card("0", "5", JAN, JAN.plusDays(30));
        assertThat(c.overlapsPeriod(JAN.plusDays(31), null)).isFalse();
        assertThat(c.overlapsPeriod(JAN.plusDays(30), null)).isTrue();
        assertThat(c.overlapsPeriod(JAN.minusDays(10), JAN.minusDays(1))).isFalse();
    }

    @Test
    @DisplayName("Changement de tarif planifié : même tranche, l'ancienne grille se termine la veille")
    void plannedReplacement() {
        RateCard old = card("0", "5", JAN, null);
        assertThat(old.sameWeightBand(new BigDecimal("0.000"), new BigDecimal("5.000"))).isTrue();
        assertThat(old.sameWeightBand(new BigDecimal("0"), null)).isFalse();
        old.expireAfter(JAN.plusMonths(1).minusDays(1));
        assertThat(old.isValidOn(JAN.plusMonths(1))).isFalse();
        assertThat(old.isExpiredOn(JAN.plusMonths(1))).isTrue();
    }
}
