/**
 * Missions (collecte, transfert, livraison, retour), colis traités et affectations chauffeur / véhicule.
 * <p>
 * Dépendances : tenant (appartenance, rôles, périmètre d'agence), carrier (agences), fleet (véhicules),
 * driver (chauffeurs), shipment (segments, incidents).
 */
@ApplicationModule(
        displayName = "Dispatch",
        allowedDependencies = {"shared", "tenant::service", "tenant::dto", "carrier::service", "carrier::dto",
                "shipment::service", "shipment::dto", "fleet::service", "fleet::dto", "driver::service", "driver::dto"})
package org.saas.logisphere.dispatch;

import org.springframework.modulith.ApplicationModule;
