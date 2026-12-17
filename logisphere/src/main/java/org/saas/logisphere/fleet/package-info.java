/**
 * Flotte des transporteurs : véhicules, capacité, documents (assurance, contrôle technique), statut et archivage.
 * <p>
 * Dépendances : tenant (appartenance et rôles), carrier (agences), subscription (quota VEHICLES),
 * shipment::dto (incidents de panne / accident), marketplace (fournit les capacités agrégées de la flotte à la
 * marketplace publique via {@code FleetCapabilitiesProvider}, sans exposer les véhicules).
 */
@ApplicationModule(
        displayName = "Fleet",
        allowedDependencies = {"shared", "tenant::service", "tenant::dto", "carrier::service", "carrier::dto",
                "subscription::service", "subscription::dto", "shipment::dto",
                "marketplace::service", "marketplace::dto"})
package org.saas.logisphere.fleet;

import org.springframework.modulith.ApplicationModule;
