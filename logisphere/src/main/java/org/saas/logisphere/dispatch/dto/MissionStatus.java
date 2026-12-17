package org.saas.logisphere.dispatch.dto;

import org.saas.logisphere.shared.domain.LifecycleStatus;

import java.util.EnumSet;
import java.util.Set;

/** Statut d'une mission (règles transverses §3.3). Toute transition non listée → 409. */
public enum MissionStatus implements LifecycleStatus<MissionStatus> {
    PLANNED,
    ASSIGNED,
    IN_PROGRESS,
    COMPLETED,
    FAILED,
    CANCELLED;

    @Override
    public Set<MissionStatus> allowedTransitions() {
        return switch (this) {
            case PLANNED -> EnumSet.of(ASSIGNED, CANCELLED);
            case ASSIGNED -> EnumSet.of(IN_PROGRESS, PLANNED, CANCELLED);
            case IN_PROGRESS -> EnumSet.of(COMPLETED, FAILED);
            case COMPLETED, FAILED, CANCELLED -> EnumSet.noneOf(MissionStatus.class);
        };
    }
}
