package org.saas.logisphere.fleet.dto;

import org.saas.logisphere.shared.domain.LifecycleStatus;

import java.util.EnumSet;
import java.util.Set;

/**
 * Statut d'un véhicule (spéc. 09 §2). Les transitions autorisées sont déclarées une seule fois ici.
 */
public enum VehicleStatus implements LifecycleStatus<VehicleStatus> {
    AVAILABLE,
    IN_USE,
    MAINTENANCE,
    OUT_OF_SERVICE;

    @Override
    public Set<VehicleStatus> allowedTransitions() {
        return switch (this) {
            case AVAILABLE -> EnumSet.of(IN_USE, MAINTENANCE, OUT_OF_SERVICE);
            case IN_USE -> EnumSet.of(AVAILABLE, MAINTENANCE, OUT_OF_SERVICE);
            case MAINTENANCE -> EnumSet.of(AVAILABLE, OUT_OF_SERVICE);
            case OUT_OF_SERVICE -> EnumSet.of(MAINTENANCE, AVAILABLE);
        };
    }
}
