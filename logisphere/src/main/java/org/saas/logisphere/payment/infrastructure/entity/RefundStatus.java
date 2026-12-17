package org.saas.logisphere.payment.infrastructure.entity;

import org.saas.logisphere.shared.domain.LifecycleStatus;

import java.util.EnumSet;
import java.util.Set;

public enum RefundStatus implements LifecycleStatus<RefundStatus> {
    PENDING,
    COMPLETED,
    FAILED;

    @Override
    public Set<RefundStatus> allowedTransitions() {
        return switch (this) {
            case PENDING -> EnumSet.of(COMPLETED, FAILED);
            case COMPLETED, FAILED -> EnumSet.noneOf(RefundStatus.class);
        };
    }
}
