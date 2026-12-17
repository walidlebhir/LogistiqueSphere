package org.saas.logisphere.shipment.infrastructure.entity;

import org.saas.logisphere.shared.domain.LifecycleStatus;

import java.util.EnumSet;
import java.util.Set;

/**
 * Cycle de vie de l'expédition et de chaque colis. DELIVERED, RETURNED, LOST et CANCELLED sont finaux :
 * un scan tardif ne peut pas faire régresser l'état.
 */
public enum ShipmentStatus implements LifecycleStatus<ShipmentStatus> {
    CREATED,
    READY_FOR_PICKUP,
    PICKED_UP,
    IN_TRANSIT,
    CUSTOMS_HOLD,
    OUT_FOR_DELIVERY,
    DELIVERED,
    DELIVERY_FAILED,
    RETURNING,
    RETURNED,
    LOST,
    CANCELLED;

    @Override
    public Set<ShipmentStatus> allowedTransitions() {
        return switch (this) {
            case CREATED -> EnumSet.of(READY_FOR_PICKUP, CANCELLED);
            case READY_FOR_PICKUP -> EnumSet.of(PICKED_UP, CANCELLED);
            case PICKED_UP -> EnumSet.of(IN_TRANSIT, OUT_FOR_DELIVERY, LOST);
            case IN_TRANSIT -> EnumSet.of(CUSTOMS_HOLD, OUT_FOR_DELIVERY, RETURNING, LOST);
            case CUSTOMS_HOLD -> EnumSet.of(IN_TRANSIT, RETURNING, LOST);
            case OUT_FOR_DELIVERY -> EnumSet.of(DELIVERED, DELIVERY_FAILED, LOST);
            case DELIVERY_FAILED -> EnumSet.of(OUT_FOR_DELIVERY, IN_TRANSIT, RETURNING);
            case RETURNING -> EnumSet.of(RETURNED, LOST);
            case DELIVERED, RETURNED, LOST, CANCELLED -> EnumSet.noneOf(ShipmentStatus.class);
        };
    }
}
