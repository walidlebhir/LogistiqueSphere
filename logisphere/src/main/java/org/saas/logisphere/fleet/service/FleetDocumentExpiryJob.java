package org.saas.logisphere.fleet.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Traitement quotidien de la flotte (US-FLT-04 CA2) : à expiration de l'assurance ou du contrôle technique,
 * le véhicule passe automatiquement hors service et ne peut plus être affecté.
 * Horaire réglable par {@code logisphere.jobs.fleet-expiry-cron} (défaut : 02:15 UTC chaque jour).
 */
@Component
class FleetDocumentExpiryJob {

    private final FleetService fleet;

    FleetDocumentExpiryJob(FleetService fleet) {
        this.fleet = fleet;
    }

    @Scheduled(cron = "${logisphere.jobs.fleet-expiry-cron:0 15 2 * * *}", zone = "UTC")
    void putExpiredVehiclesOutOfService() {
        fleet.putVehiclesWithExpiredDocumentsOutOfService();
    }
}
