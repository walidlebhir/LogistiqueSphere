package org.saas.logisphere.shared.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MoneyTest {

    @Test
    void keepsTwoDecimalsWithoutFloatingPointErrors() {
        Money total = Money.of("0.10", "MAD").add(Money.of("0.20", "MAD"));
        assertThat(total.amount()).isEqualByComparingTo("0.30");
        assertThat(total.amount().scale()).isEqualTo(2);
    }

    @Test
    void rejectsMoreThanTwoDecimals() {
        assertThatThrownBy(() -> Money.of("10.005", "MAD")).isInstanceOf(DomainException.class);
    }

    @Test
    void acceptsTrailingZerosBeyondScale() {
        assertThat(Money.of("10.500", "MAD").amount()).isEqualByComparingTo("10.50");
    }

    @Test
    void refusesToMixCurrencies() {
        assertThatThrownBy(() -> Money.of("1.00", "MAD").add(Money.of("1.00", "EUR")))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void rejectsUnknownCurrency() {
        assertThatThrownBy(() -> Money.of("1.00", "XXZ")).isInstanceOf(DomainException.class);
    }

    @Test
    void percentageUsesBankersRounding() {
        assertThat(Money.of("200.00", "MAD").percentage(new BigDecimal("10")).amount()).isEqualByComparingTo("20.00");
        assertThat(Money.of("0.25", "MAD").percentage(new BigDecimal("10")).amount()).isEqualByComparingTo("0.02");
    }
}
