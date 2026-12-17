package org.saas.logisphere.dispatch.dto;

import org.saas.logisphere.shared.domain.LifecycleStatus;

import java.util.EnumSet;
import java.util.Set;

/** Statut d'une affectation : PROPOSED → ACCEPTED | DECLINED, puis éventuellement REVOKED. */
public enum AssignmentStatus implements LifecycleStatus<AssignmentStatus> {
    PROPOSED,
    ACCEPTED,
    DECLINED,
    REVOKED;

    @Override
    public Set<AssignmentStatus> allowedTransitions() {
        return switch (this) {
            case PROPOSED -> EnumSet.of(ACCEPTED, DECLINED, REVOKED);
            case ACCEPTED -> EnumSet.of(REVOKED);
            case DECLINED, REVOKED -> EnumSet.noneOf(AssignmentStatus.class);
        };
    }

    public boolean isActive() {
        return this == PROPOSED || this == ACCEPTED;
    }
}
