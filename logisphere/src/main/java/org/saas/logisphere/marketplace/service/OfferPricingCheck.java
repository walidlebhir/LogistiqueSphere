package org.saas.logisphere.marketplace.service;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Point d'extension implémenté par le module pricing : RG-COM-01, une offre n'est soumise à validation que si elle
 * a au moins une grille tarifaire valide aujourd'hui ou dans le futur.
 * <p>
 * Inversion de dépendance (comme {@link FleetCapabilitiesProvider}) : pricing dépend de marketplace, la marketplace
 * ne peut donc pas appeler pricing directement sans créer de cycle entre modules.
 */
public interface OfferPricingCheck {

    boolean hasCurrentOrFutureRateCard(UUID tenantId, UUID serviceOfferId, LocalDate today);
}
