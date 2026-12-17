package org.saas.logisphere.shipment.service;

import org.saas.logisphere.booking.dto.BookingConfirmed;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Écoute les événements du module booking. {@code @ApplicationModuleListener} : transaction séparée, après validation
 * de l'émetteur ; idempotent (un événement rejoué ne duplique rien) ; délègue au service.
 */
@Component
class ShipmentEventListener {

    private final ShipmentService shipments;

    ShipmentEventListener(ShipmentService shipments) {
        this.shipments = shipments;
    }

    /** Réservation confirmée : création de l'expédition et du colis (US-COM-08 CA3). */
    @ApplicationModuleListener
    void on(BookingConfirmed event) {
        shipments.createForConfirmedBooking(event.bookingId(), event.tenantId(), event.shipment());
    }
}
