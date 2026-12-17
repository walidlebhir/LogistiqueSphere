package org.saas.logisphere.payment.infrastructure.entity;

import org.saas.logisphere.shared.domain.LifecycleStatus;

import java.util.EnumSet;
import java.util.Set;

/**
 * États du paiement, pilotés par les événements confirmés du PSP. CANCELLED couvre l'annulation
 * d'une autorisation (réservation refusée avant capture).
 */
public enum PaymentStatus implements LifecycleStatus<PaymentStatus> {
    PENDING,
    AUTHORIZED,
    CAPTURED,
    FAILED,
    CANCELLED,
    PARTIALLY_REFUNDED,
    REFUNDED,
    DISPUTED;

    @Override
    public Set<PaymentStatus> allowedTransitions() {
        return switch (this) {
            case PENDING -> EnumSet.of(AUTHORIZED, CAPTURED, FAILED, CANCELLED);
            case AUTHORIZED -> EnumSet.of(CAPTURED, FAILED, CANCELLED);
            case CAPTURED -> EnumSet.of(PARTIALLY_REFUNDED, REFUNDED, DISPUTED);
            case PARTIALLY_REFUNDED -> EnumSet.of(REFUNDED, DISPUTED);
            case DISPUTED -> EnumSet.of(CAPTURED, PARTIALLY_REFUNDED, REFUNDED);
            case FAILED, CANCELLED, REFUNDED -> EnumSet.noneOf(PaymentStatus.class);
        };
    }
}
