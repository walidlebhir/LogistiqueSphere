package org.saas.logisphere.shipment.dto;

import org.saas.logisphere.shared.domain.LifecycleStatus;

import java.util.EnumSet;
import java.util.Set;

/** Statut d'un incident : OPEN → ESCALATED → RESOLVED, ou OPEN → RESOLVED. */
public enum IncidentStatus implements LifecycleStatus<IncidentStatus> {
    OPEN,
    ESCALATED,
    RESOLVED;

    @Override
    public Set<IncidentStatus> allowedTransitions() {
        return switch (this) {
            case OPEN -> EnumSet.of(ESCALATED, RESOLVED);
            case ESCALATED -> EnumSet.of(RESOLVED);
            case RESOLVED -> EnumSet.noneOf(IncidentStatus.class);
        };
    }
}
