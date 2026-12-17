package org.saas.logisphere.marketplace.infrastructure.entity;

import org.saas.logisphere.shared.domain.LifecycleStatus;

import java.util.EnumSet;
import java.util.Set;

public enum OfferStatus implements LifecycleStatus<OfferStatus> {
    DRAFT,
    PENDING_VALIDATION,
    PUBLISHED,
    SUSPENDED;

    @Override
    public Set<OfferStatus> allowedTransitions() {
        return switch (this) {
            case DRAFT -> EnumSet.of(PENDING_VALIDATION);
            case PENDING_VALIDATION -> EnumSet.of(PUBLISHED, DRAFT);
            case PUBLISHED -> EnumSet.of(SUSPENDED);
            case SUSPENDED -> EnumSet.of(PUBLISHED, DRAFT);
        };
    }
}
