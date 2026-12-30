/**
 * Historique d'événements de suivi en ajout seul, dédupliqué par clé d'idempotence.
 */
@ApplicationModule(
        displayName = "Tracking",
        allowedDependencies = {"shared", "shipment::service", "shipment::dto", "dispatch::service", "dispatch::dto", "document::service", "document::dto"})
package org.saas.logisphere.tracking;

import org.springframework.modulith.ApplicationModule;
