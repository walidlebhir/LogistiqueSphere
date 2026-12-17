package org.saas.logisphere.payment.infrastructure.entity;

import org.junit.jupiter.api.Test;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Money;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentTest {

    private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");

    private Payment captured() {
        Payment payment = Payment.initiate(UUID.randomUUID(), "psp-sandbox", PaymentMethod.CARD,
                Money.of("200.00", "MAD"), 1, NOW);
        payment.linkPspReference("pi_123");
        payment.markAuthorized(NOW);
        payment.markCaptured(NOW);
        return payment;
    }

    @Test
    void partialThenFullRefund() {
        Payment payment = captured();
        Refund first = payment.requestRefund(Money.of("50.00", "MAD"), "DAMAGE", NOW);
        payment.completeRefund(first.getId(), "re_1", NOW);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PARTIALLY_REFUNDED);

        Refund second = payment.requestRefund(Money.of("150.00", "MAD"), "CANCEL", NOW);
        payment.completeRefund(second.getId(), "re_2", NOW);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(payment.refundedAmount()).isEqualTo(Money.of("200.00", "MAD"));
    }

    @Test
    void refundsCannotExceedCapturedAmountEvenWhilePending() {
        Payment payment = captured();
        payment.requestRefund(Money.of("150.00", "MAD"), "X", NOW);
        assertThatThrownBy(() -> payment.requestRefund(Money.of("60.00", "MAD"), "Y", NOW))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void cannotRefundUncapturedPayment() {
        Payment payment = Payment.initiate(UUID.randomUUID(), "psp-sandbox", PaymentMethod.CARD,
                Money.of("200.00", "MAD"), 1, NOW);
        assertThatThrownBy(() -> payment.requestRefund(Money.of("10.00", "MAD"), "X", NOW))
                .isInstanceOf(DomainException.class);
    }
}
