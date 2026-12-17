package org.saas.logisphere.settlement.infrastructure.entity;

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

class SettlementTest {

    private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");

    @Test
    void commissionSplitsBookingAmount() {
        Commission commission = Commission.calculate(UUID.randomUUID(), UUID.randomUUID(), "RULE-1",
                new BigDecimal("10.00"), Money.of("200.00", "MAD"));
        assertThat(commission.commission()).isEqualTo(Money.of("20.00", "MAD"));
        assertThat(commission.carrierGross()).isEqualTo(Money.of("180.00", "MAD"));
    }

    @Test
    void refundAdjustsCommissionWithoutChangingOriginalAmounts() {
        Commission commission = Commission.calculate(UUID.randomUUID(), UUID.randomUUID(), "RULE-1",
                new BigDecimal("10.00"), Money.of("200.00", "MAD"));
        commission.adjustForRefunds(Money.of("50.00", "MAD"));
        assertThat(commission.effectiveCommission()).isEqualTo(Money.of("15.00", "MAD"));
        assertThat(commission.commission()).isEqualTo(Money.of("20.00", "MAD"));
    }

    @Test
    void totalsAreComputedFromLinesAndPaidOnlyAfterProcessing() {
        Settlement settlement = Settlement.open(UUID.randomUUID(), LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 7), "MAD", NOW);
        settlement.addLine(UUID.randomUUID(), null, Money.of("200.00", "MAD"), Money.of("20.00", "MAD"),
                Money.zero("MAD"));
        settlement.addLine(UUID.randomUUID(), null, Money.of("100.00", "MAD"), Money.of("10.00", "MAD"),
                Money.of("30.00", "MAD"));
        assertThat(settlement.getNet()).isEqualTo(Money.of("240.00", "MAD"));

        assertThatThrownBy(() -> settlement.markPaid("PO-1", NOW)).isInstanceOf(InvalidStateTransitionException.class);
        settlement.markEligible();
        settlement.startPayout();
        settlement.markPaid("PO-1", NOW);
        assertThat(settlement.getStatus()).isEqualTo(SettlementStatus.PAID);
    }

    @Test
    void rejectsMixedCurrenciesAndDuplicateBookings() {
        Settlement settlement = Settlement.open(UUID.randomUUID(), LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 7), "MAD", NOW);
        UUID booking = UUID.randomUUID();
        settlement.addLine(booking, null, Money.of("10.00", "MAD"), Money.zero("MAD"), Money.zero("MAD"));
        assertThatThrownBy(() -> settlement.addLine(UUID.randomUUID(), null, Money.of("10.00", "EUR"),
                Money.zero("EUR"), Money.zero("EUR"))).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> settlement.addLine(booking, null, Money.of("10.00", "MAD"),
                Money.zero("MAD"), Money.zero("MAD"))).isInstanceOf(DomainException.class);
    }
}
