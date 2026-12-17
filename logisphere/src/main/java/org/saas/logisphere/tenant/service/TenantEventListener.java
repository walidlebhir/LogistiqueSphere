package org.saas.logisphere.tenant.service;

import org.saas.logisphere.identity.dto.UserActivated;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Écoute les événements d'identity : quand un compte invité est activé, ses invitations
 * d'entreprise en attente deviennent des appartenances actives. Idempotent (seules les INVITED changent).
 */
@Component
class TenantEventListener {

    private final TenantService tenants;

    TenantEventListener(TenantService tenants) {
        this.tenants = tenants;
    }

    @ApplicationModuleListener
    void on(UserActivated event) {
        tenants.activatePendingMemberships(event.userId());
    }
}
