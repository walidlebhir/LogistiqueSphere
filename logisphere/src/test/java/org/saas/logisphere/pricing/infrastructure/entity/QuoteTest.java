package org.saas.logisphere.pricing.infrastructure.entity;

import org.junit.jupiter.api.Test;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.InvalidStateTransitionException;
import org.saas.logisphere.shared.domain.Money;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class QuoteTest {

    private static final Instant ISSUED_AT = Instant.parse("2026-12-13T10:00:00Z");
    private final UUID customer = UUID.randomUUID();

    private Quote quote(Instant validUntil) {
        QuoteAmounts amounts = new QuoteAmounts(Money.of("150.00", "MAD"), Money.of("20.00", "MAD"),
                Money.of("10.00", "MAD"), Money.of("36.00", "MAD"), Money.of("16.00", "MAD"));
        return Quote.issue(new Quote.Issue(customer, UUID.randomUUID(), UUID.randomUUID(), null, null, null, 1,
                new BigDecimal("4.000"), new BigDecimal("6.000"), new BigDecimal("6.000"), amounts, null, null, null,
                validUntil, false, "{}"));
    }

    @Test
    void totalIsBasePlusSurchargesOptionsTaxesMinusDiscount() {
        assertThat(quote(ISSUED_AT.plusSeconds(3600)).total()).isEqualTo(Money.of("200.00", "MAD"));
    }

    @Test
    void ownerCanAcceptValidQuote() {
        Quote quote = quote(ISSUED_AT.plusSeconds(3600));
        quote.accept(customer, ISSUED_AT.plusSeconds(60));
        assertThat(quote.getStatus()).isEqualTo(QuoteStatus.ACCEPTED);
    }

    @Test
    void expiredQuoteCannotBeAccepted() {
        Quote quote = quote(ISSUED_AT.plusSeconds(3600));
        assertThatThrownBy(() -> quote.accept(customer, ISSUED_AT.plusSeconds(3600)))
                .isInstanceOf(QuoteExpiredException.class);
        assertThat(quote.getStatus()).isEqualTo(QuoteStatus.EXPIRED);
    }

    @Test
    void anotherCustomerCannotAcceptQuote() {
        Quote quote = quote(ISSUED_AT.plusSeconds(3600));
        assertThatThrownBy(() -> quote.accept(UUID.randomUUID(), ISSUED_AT)).isInstanceOf(DomainException.class);
    }

    @Test
    void acceptedQuoteCannotBeAcceptedOrCancelledAgain() {
        Quote quote = quote(ISSUED_AT.plusSeconds(3600));
        quote.accept(customer, ISSUED_AT);
        assertThatThrownBy(quote::cancel).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void rateCardUsesChargeableWeightAndMinimumPrice() {
        RateCard card = RateCard.define(UUID.randomUUID(), UUID.randomUUID(), null, null, BigDecimal.ZERO, null,
                Money.of("30.00", "MAD"), Money.of("5.00", "MAD"), Money.of("40.00", "MAD"), 5000, null,
                LocalDate.of(2026, 1, 1), null);
        BigDecimal volumetric = card.volumetricWeightKg(new BigDecimal("50"), new BigDecimal("40"), new BigDecimal("30"));
        assertThat(volumetric).isEqualByComparingTo("12.000");
        BigDecimal chargeable = card.chargeableWeightKg(new BigDecimal("4.000"), volumetric);
        assertThat(card.transportPrice(chargeable)).isEqualTo(Money.of("90.00", "MAD"));
        assertThat(card.transportPrice(new BigDecimal("1.000"))).isEqualTo(Money.of("40.00", "MAD"));
    }
}
