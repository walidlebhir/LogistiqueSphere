/**
 * Réservations : cycle de vie, snapshot du devis et de la commission, réservation des demandes d'expédition B2B
 * et file des demandes du transporteur (acceptation manuelle ou automatique, SLA).
 */
@ApplicationModule(
        displayName = "Booking",
        allowedDependencies = {"shared", "pricing::service", "pricing::dto", "customer::service", "customer::dto",
                "carrier::service", "carrier::dto", "marketplace::service", "marketplace::dto",
                "subscription::service", "subscription::dto", "tenant::service", "tenant::dto"})
package org.saas.logisphere.booking;

import org.springframework.modulith.ApplicationModule;
