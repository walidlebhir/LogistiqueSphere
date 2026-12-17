package org.saas.logisphere.carrier.service;

import org.saas.logisphere.tenant.dto.TenantProvisioned;
import org.saas.logisphere.tenant.dto.TenantStatusChanged;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Réagit au cycle de vie des tenants. Les deux traitements sont idempotents :
 * un événement rejoué ne crée pas de second profil et ne change pas un profil déjà masqué.
 */
@Component
class CarrierEventListener {

    private final CarrierService carriers;

    CarrierEventListener(CarrierService carriers) {
        this.carriers = carriers;
    }

    /** Tenant créé directement par Odoo : on crée le profil transporteur s'il n'existe pas encore. */
    @ApplicationModuleListener
    void on(TenantProvisioned event) {
        carriers.ensureProfile(event.tenantId(), event.name());
    }

    /** Tenant suspendu ou clôturé : l'entreprise est retirée de la marketplace. */
    @ApplicationModuleListener
    void on(TenantStatusChanged event) {
        if ("SUSPENDED".equals(event.newStatus()) || "CLOSED".equals(event.newStatus())) {
            carriers.hideBecauseTenantInactive(event.tenantId());
        }
    }
}
