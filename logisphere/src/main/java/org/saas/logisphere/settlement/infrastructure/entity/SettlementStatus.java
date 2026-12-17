package org.saas.logisphere.settlement.infrastructure.entity;

import org.saas.logisphere.shared.domain.LifecycleStatus;

import java.util.EnumSet;
import java.util.Set;

/** Le paiement effectif (PAID) n'est enregistré que sur confirmation du PSP. */
public enum SettlementStatus implements LifecycleStatus<SettlementStatus> {
    PENDING,
    ELIGIBLE,
    ON_HOLD,
    PROCESSING,
    PAID,
    FAILED,
    RECONCILED;

    @Override
    public Set<SettlementStatus> allowedTransitions() {
        return switch (this) {
            case PENDING -> EnumSet.of(ELIGIBLE, ON_HOLD);
            case ELIGIBLE -> EnumSet.of(PROCESSING, ON_HOLD);
            case ON_HOLD -> EnumSet.of(ELIGIBLE, PENDING);
            case PROCESSING -> EnumSet.of(PAID, FAILED);
            case FAILED -> EnumSet.of(ELIGIBLE, ON_HOLD);
            case PAID -> EnumSet.of(RECONCILED);
            case RECONCILED -> EnumSet.noneOf(SettlementStatus.class);
        };
    }
}
