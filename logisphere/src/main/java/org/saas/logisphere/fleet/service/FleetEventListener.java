package org.saas.logisphere.fleet.service;

import org.saas.logisphere.shipment.dto.IncidentReported;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Réagit aux événements des autres modules qui concernent la flotte.
 * <p>
 * {@code @ApplicationModuleListener} : exécuté après validation de la transaction émettrice, dans sa propre
 * transaction. Idempotent : un événement rejoué ne change rien de plus. Délègue au service.
 */
@Component
class FleetEventListener {

    private final FleetService fleet;

    FleetEventListener(FleetService fleet) {
        this.fleet = fleet;
    }

    /** Panne ou accident déclaré sur un véhicule : il passe hors service (US-DRV-11 CA2, US-FLT-05). */
    @ApplicationModuleListener
    void on(IncidentReported event) {
        if (event.vehicleId() != null && ("BREAKDOWN".equals(event.type()) || "ACCIDENT".equals(event.type()))) {
            fleet.putOutOfServiceAfterIncident(event.tenantId(), event.vehicleId(), event.incidentId());
        }
    }
}
