package org.saas.logisphere.tenant.infrastructure.entity;

import org.saas.logisphere.shared.domain.LifecycleStatus;

import java.util.EnumSet;
import java.util.Set;

public enum EmployeeStatus implements LifecycleStatus<EmployeeStatus> {
    INVITED,
    ACTIVE,
    DISABLED;

    @Override
    public Set<EmployeeStatus> allowedTransitions() {
        return switch (this) {
            case INVITED -> EnumSet.of(ACTIVE, DISABLED);
            case ACTIVE -> EnumSet.of(DISABLED);
            case DISABLED -> EnumSet.of(ACTIVE);
        };
    }
}
