package org.saas.logisphere.pricing.infrastructure.entity;

import org.saas.logisphere.shared.domain.LifecycleStatus;

import java.util.EnumSet;
import java.util.Set;

public enum QuoteStatus implements LifecycleStatus<QuoteStatus> {
    ISSUED,
    ACCEPTED,
    EXPIRED,
    CANCELLED;

    @Override
    public Set<QuoteStatus> allowedTransitions() {
        return switch (this) {
            case ISSUED -> EnumSet.of(ACCEPTED, EXPIRED, CANCELLED);
            case ACCEPTED, EXPIRED, CANCELLED -> EnumSet.noneOf(QuoteStatus.class);
        };
    }
}
