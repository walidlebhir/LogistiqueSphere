package org.saas.logisphere.tenant.infrastructure.entity;

import org.saas.logisphere.shared.domain.LifecycleStatus;

import java.util.EnumSet;
import java.util.Set;

/**
 * Cycle de vie du transporteur (spéc. §6.4). Les étapes DRAFT à APPROVED sont pilotées par Odoo ;
 * Spring Boot reçoit le tenant à partir de PROVISIONING. CLOSED est final.
 */
public enum TenantStatus implements LifecycleStatus<TenantStatus> {
    DRAFT,
    UNDER_REVIEW,
    APPROVED,
    PROVISIONING,
    ACTIVE,
    SUSPENDED,
    CLOSED;

    @Override
    public Set<TenantStatus> allowedTransitions() {
        return switch (this) {
            case DRAFT -> EnumSet.of(UNDER_REVIEW);
            case UNDER_REVIEW -> EnumSet.of(APPROVED, DRAFT);
            case APPROVED -> EnumSet.of(PROVISIONING);
            case PROVISIONING -> EnumSet.of(ACTIVE);
            case ACTIVE -> EnumSet.of(SUSPENDED, CLOSED);
            case SUSPENDED -> EnumSet.of(ACTIVE, CLOSED);
            case CLOSED -> EnumSet.noneOf(TenantStatus.class);
        };
    }
}
