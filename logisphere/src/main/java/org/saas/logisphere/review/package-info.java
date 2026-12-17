/**
 * Avis clients vérifiés après livraison, modération et réponse du transporteur.
 * Fournit les avis approuvés à la marketplace publique via {@code PublicReviewsProvider}.
 */
@ApplicationModule(
        displayName = "Review",
        allowedDependencies = {"shared", "shipment::service", "shipment::dto", "customer::service", "customer::dto",
                "marketplace::service", "marketplace::dto"})
package org.saas.logisphere.review;

import org.springframework.modulith.ApplicationModule;
