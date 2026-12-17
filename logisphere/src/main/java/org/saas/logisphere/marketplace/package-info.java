/**
 * Catalogue des offres de service publiées par les transporteurs éligibles, et gestion des offres par le
 * commercial du transporteur (création, soumission à LogiFlow, suspension).
 */
@ApplicationModule(
        displayName = "Marketplace",
        allowedDependencies = {"shared", "tenant::service", "tenant::dto", "carrier::service", "carrier::dto",
                "subscription::service", "subscription::dto"})
package org.saas.logisphere.marketplace;

import org.springframework.modulith.ApplicationModule;
