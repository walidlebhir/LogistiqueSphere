/**
 * Modèles de lecture (indicateurs). Jamais source de vérité financière ou opérationnelle.
 */
@ApplicationModule(
        displayName = "Analytics",
        allowedDependencies = {"shared", "booking::service", "booking::dto", "shipment::service", "shipment::dto", "settlement::service", "settlement::dto"})
package org.saas.logisphere.analytics;

import org.springframework.modulith.ApplicationModule;
