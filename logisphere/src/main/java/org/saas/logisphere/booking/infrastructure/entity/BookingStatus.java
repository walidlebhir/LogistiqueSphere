package org.saas.logisphere.booking.infrastructure.entity;

import org.saas.logisphere.shared.domain.LifecycleStatus;

import java.util.EnumSet;
import java.util.Set;

/**
 * Cycle de vie de la réservation (spéc. §8.2). QUOTED -> PENDING_ACCEPTANCE sans prépaiement
 * couvre le paiement à la livraison (COD). REJECTED et CANCELLED sont finaux.
 */
public enum BookingStatus implements LifecycleStatus<BookingStatus> {
    DRAFT,
    QUOTED,
    PENDING_PAYMENT,
    PENDING_ACCEPTANCE,
    CONFIRMED,
    REJECTED,
    CANCELLED;

    @Override
    public Set<BookingStatus> allowedTransitions() {
        return switch (this) {
            case DRAFT -> EnumSet.of(QUOTED, CANCELLED);
            case QUOTED -> EnumSet.of(PENDING_PAYMENT, PENDING_ACCEPTANCE, CANCELLED);
            case PENDING_PAYMENT -> EnumSet.of(PENDING_ACCEPTANCE, CANCELLED);
            case PENDING_ACCEPTANCE -> EnumSet.of(CONFIRMED, REJECTED, CANCELLED);
            case CONFIRMED -> EnumSet.of(CANCELLED);
            case REJECTED, CANCELLED -> EnumSet.noneOf(BookingStatus.class);
        };
    }
}
