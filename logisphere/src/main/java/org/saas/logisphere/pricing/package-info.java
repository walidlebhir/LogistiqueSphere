/**
 * Grilles tarifaires versionnées, moteur de calcul des prix et devis à durée de validité.
 */
@ApplicationModule(
        displayName = "Pricing",
        allowedDependencies = {"shared", "tenant::service", "tenant::dto", "carrier::service", "carrier::dto",
                "marketplace::service", "marketplace::dto"})
package org.saas.logisphere.pricing;

import org.springframework.modulith.ApplicationModule;
