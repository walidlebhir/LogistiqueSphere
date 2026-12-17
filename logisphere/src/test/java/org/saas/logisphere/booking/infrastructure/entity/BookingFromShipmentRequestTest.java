package org.saas.logisphere.booking.infrastructure.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.InvalidStateTransitionException;
import org.saas.logisphere.shared.domain.Money;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Réservation d'une demande d'expédition B2B (spec 03 US-B2B-04/06, spec 05 US-COM-08, US-ADM-06). */
class BookingFromShipmentRequestTest {

    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");
    private static final Instant DUE = NOW.plus(Duration.ofHours(24));

    private static Booking quoted(PaymentMode mode) {
        Booking booking = Booking.fromShipmentRequest(new Booking.NewBooking(BookingChannel.MARKETPLACE,
                        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                        PickupMode.AGENCY_DROPOFF, null, null, null, null),
                new Booking.ShipmentRequestLink(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), mode,
                        "{\"weightKg\":2}", Money.of("350.00", "MAD")),
                NOW);
        booking.attachQuote(UUID.randomUUID(), Money.of("58.80", "MAD"), "{}", null);
        return booking;
    }

    @Test
    @DisplayName("Compte professionnel : QUOTED → PENDING_ACCEPTANCE avec échéance SLA, sans prépaiement")
    void onAccountGoesToCarrier() {
        Booking booking = quoted(PaymentMode.ON_ACCOUNT);
        booking.submit(DUE);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.PENDING_ACCEPTANCE);
        assertThat(booking.getAcceptanceDueAt()).isEqualTo(DUE);
        assertThat(booking.getCod()).isEqualTo(Money.of("350.00", "MAD"));
        assertThat(booking.isFromShipmentRequest()).isTrue();
        assertThat(booking.isAcceptanceOverdue(DUE.minusSeconds(1))).isFalse();
        assertThat(booking.isAcceptanceOverdue(DUE)).isTrue();
    }

    @Test
    @DisplayName("Paiement en ligne : la réservation attend le paiement (pas encore chez le transporteur)")
    void onlinePaymentWaits() {
        Booking booking = quoted(PaymentMode.ONLINE);
        booking.submit(DUE);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
        assertThat(booking.getAcceptanceDueAt()).isNull();
    }

    @Test
    @DisplayName("Acceptation : CONFIRMED, numéro de suivi attribué une seule fois, échéance effacée")
    void confirmationAssignsTrackingNumber() {
        Booking booking = quoted(PaymentMode.ON_ACCOUNT);
        booking.submit(DUE);
        String tracking = Booking.newTrackingNumber();
        booking.confirm(NOW, tracking);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(booking.getTrackingNumber()).isEqualTo(tracking).matches("LS\\d{12}");
        assertThat(booking.getAcceptanceDueAt()).isNull();
        assertThatThrownBy(() -> booking.confirm(NOW, Booking.newTrackingNumber()))
                .isInstanceOf(InvalidStateTransitionException.class);
        assertThat(booking.getTrackingNumber()).isEqualTo(tracking);
    }

    @Test
    @DisplayName("Refus : motif obligatoire ; état final, aucune acceptation ensuite")
    void rejectionNeedsReasonAndIsFinal() {
        Booking booking = quoted(PaymentMode.ON_ACCOUNT);
        booking.submit(DUE);
        assertThatThrownBy(() -> booking.reject(" ", NOW)).isInstanceOf(DomainException.class);
        booking.reject("CAPACITY", NOW);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.REJECTED);
        assertThatThrownBy(() -> booking.confirm(NOW, "LS000000000001"))
                .isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    @DisplayName("Un contre-remboursement négatif est refusé")
    void negativeCodRefused() {
        assertThatThrownBy(() -> Booking.fromShipmentRequest(new Booking.NewBooking(BookingChannel.MARKETPLACE,
                        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                        PickupMode.AGENCY_DROPOFF, null, null, null, null),
                new Booking.ShipmentRequestLink(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                        PaymentMode.ON_ACCOUNT, "{}", Money.of("-1.00", "MAD")), NOW))
                .isInstanceOf(DomainException.class);
    }
}
