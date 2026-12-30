package org.saas.logisphere.shipment.service;

import org.saas.logisphere.booking.dto.BookingConfirmed;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.event.TransactionPhase;

/**
 * BookingConfirmed avant commit : la réservation, son expédition et son colis sont atomiques.
 * Le traitement critique ne dépend pas d'une publication asynchrone non durable.
 */
@Component
class ShipmentEventListener {
    private final ShipmentService shipments;

    ShipmentEventListener(ShipmentService shipments) {
        this.shipments = shipments;
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    void on(BookingConfirmed event) {
        shipments.createForConfirmedBooking(event.bookingId(), event.tenantId());
    }
}
