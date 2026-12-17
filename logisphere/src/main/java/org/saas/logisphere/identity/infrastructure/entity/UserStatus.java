package org.saas.logisphere.identity.infrastructure.entity;

import org.saas.logisphere.shared.domain.LifecycleStatus;

import java.util.EnumSet;
import java.util.Set;

/** INVITED : compte créé par invitation, sans mot de passe tant qu'il n'est pas activé. */
public enum UserStatus implements LifecycleStatus<UserStatus> {
    INVITED,
    ACTIVE,
    LOCKED,
    DISABLED;

    @Override
    public Set<UserStatus> allowedTransitions() {
        return switch (this) {
            case INVITED -> EnumSet.of(ACTIVE, DISABLED);
            case ACTIVE -> EnumSet.of(LOCKED, DISABLED);
            case LOCKED -> EnumSet.of(ACTIVE, DISABLED);
            case DISABLED -> EnumSet.of(ACTIVE);
        };
    }
}
