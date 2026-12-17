package org.saas.logisphere.review.infrastructure.entity;

import org.saas.logisphere.shared.domain.LifecycleStatus;

import java.util.EnumSet;
import java.util.Set;

public enum ModerationStatus implements LifecycleStatus<ModerationStatus> {
    PENDING,
    APPROVED,
    REJECTED;

    @Override
    public Set<ModerationStatus> allowedTransitions() {
        return switch (this) {
            case PENDING -> EnumSet.of(APPROVED, REJECTED);
            case APPROVED -> EnumSet.of(REJECTED);
            case REJECTED -> EnumSet.noneOf(ModerationStatus.class);
        };
    }
}
