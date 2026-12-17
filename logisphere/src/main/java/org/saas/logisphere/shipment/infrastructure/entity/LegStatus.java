package org.saas.logisphere.shipment.infrastructure.entity;

import org.saas.logisphere.shared.domain.LifecycleStatus;

import java.util.EnumSet;
import java.util.Set;

public enum LegStatus implements LifecycleStatus<LegStatus> {
    PLANNED,
    ASSIGNED,
    STARTED,
    HANDED_OVER,
    COMPLETED,
    FAILED;

    @Override
    public Set<LegStatus> allowedTransitions() {
        return switch (this) {
            case PLANNED -> EnumSet.of(ASSIGNED, FAILED);
            case ASSIGNED -> EnumSet.of(STARTED, PLANNED, FAILED);
            case STARTED -> EnumSet.of(HANDED_OVER, COMPLETED, FAILED);
            case HANDED_OVER -> EnumSet.of(COMPLETED, FAILED);
            case COMPLETED, FAILED -> EnumSet.noneOf(LegStatus.class);
        };
    }
}
