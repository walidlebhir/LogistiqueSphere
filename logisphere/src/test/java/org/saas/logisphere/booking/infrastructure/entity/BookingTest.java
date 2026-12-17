package org.saas.logisphere.booking.infrastructure.entity;

import org.junit.jupiter.api.Test;
import org.saas.logisphere.shared.domain.InvalidStateTransitionException;
import org.saas.logisphere.shared.domain.Money;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BookingTest {

    private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");

    private Booking draft() {
        return Booking.draft(new Booking.NewBooking(BookingChannel.MARKETPLACE, UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), PickupMode.HOME_PICKUP, null, null, null, "key-1"), NOW);
    }

    @Test
    void followsPrepaidLifecycle() {
        Booking booking = draft();
        booking.attachQuote(UUID.randomUUID(), Money.of("200.00", "MAD"), "{}", "{}");
        booking.awaitPayment();
        booking.paymentSecured();
        booking.confirm(NOW);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(booking.getReference()).startsWith("BK-").hasSize(13);
    }

    @Test
    void cashOnDeliverySkipsPrepayment() {
        Booking booking = draft();
        booking.attachQuote(UUID.randomUUID(), Money.of("80.00", "MAD"), "{}", null);
        booking.submitWithoutPrepayment();
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.PENDING_ACCEPTANCE);
    }

    @Test
    void cannotConfirmWithoutQuoteAndPayment() {
        Booking booking = draft();
        assertThatThrownBy(() -> booking.confirm(NOW)).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void rejectedBookingIsFinal() {
        Booking booking = draft();
        booking.attachQuote(UUID.randomUUID(), Money.of("200.00", "MAD"), "{}", null);
        booking.submitWithoutPrepayment();
        booking.reject("Capacité insuffisante", NOW);
        assertThatThrownBy(() -> booking.confirm(NOW)).isInstanceOf(InvalidStateTransitionException.class);
        assertThatThrownBy(() -> booking.cancel("x", NOW)).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void quoteFreezesTotalAndCannotBeAttachedTwice() {
        Booking booking = draft();
        booking.attachQuote(UUID.randomUUID(), Money.of("200.00", "MAD"), "{}", null);
        assertThat(booking.getTotal()).isEqualTo(Money.of("200.00", "MAD"));
        assertThatThrownBy(() -> booking.attachQuote(UUID.randomUUID(), Money.of("1.00", "MAD"), "{}", null))
                .isInstanceOf(org.saas.logisphere.shared.domain.DomainException.class);
    }
}
