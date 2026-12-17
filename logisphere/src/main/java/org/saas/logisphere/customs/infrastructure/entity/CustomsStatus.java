package org.saas.logisphere.customs.infrastructure.entity;

import org.saas.logisphere.shared.domain.LifecycleStatus;

import java.util.EnumSet;
import java.util.Set;

public enum CustomsStatus implements LifecycleStatus<CustomsStatus> {
    DRAFT,
    SUBMITTED,
    CLEARED,
    HELD,
    REJECTED;

    @Override
    public Set<CustomsStatus> allowedTransitions() {
        return switch (this) {
            case DRAFT -> EnumSet.of(SUBMITTED);
            case SUBMITTED -> EnumSet.of(CLEARED, HELD, REJECTED);
            case HELD -> EnumSet.of(CLEARED, REJECTED);
            case REJECTED -> EnumSet.of(DRAFT);
            case CLEARED -> EnumSet.noneOf(CustomsStatus.class);
        };
    }
}
