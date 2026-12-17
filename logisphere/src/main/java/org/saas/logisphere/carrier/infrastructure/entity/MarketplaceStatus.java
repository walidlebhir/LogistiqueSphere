package org.saas.logisphere.carrier.infrastructure.entity;

import org.saas.logisphere.shared.domain.LifecycleStatus;

import java.util.EnumSet;
import java.util.Set;

/** Visibilité du profil public. La conformité (documents, licences) est décidée dans Odoo. */
public enum MarketplaceStatus implements LifecycleStatus<MarketplaceStatus> {
    HIDDEN,
    PENDING_VALIDATION,
    PUBLISHED,
    BLOCKED;

    @Override
    public Set<MarketplaceStatus> allowedTransitions() {
        return switch (this) {
            case HIDDEN -> EnumSet.of(PENDING_VALIDATION, BLOCKED);
            case PENDING_VALIDATION -> EnumSet.of(PUBLISHED, HIDDEN, BLOCKED);
            case PUBLISHED -> EnumSet.of(HIDDEN, BLOCKED);
            case BLOCKED -> EnumSet.of(HIDDEN);
        };
    }
}
