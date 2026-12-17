/**
 * Expéditions, colis, segments de transport, preuves de livraison et incidents.
 * <p>
 * Dépend de tenant pour vérifier l'appartenance et le rôle avant toute action sur une donnée du transporteur.
 */
@ApplicationModule(
        displayName = "Shipment",
        allowedDependencies = {"shared", "booking::service", "booking::dto", "tenant::service", "tenant::dto"})
package org.saas.logisphere.shipment;

import org.springframework.modulith.ApplicationModule;
