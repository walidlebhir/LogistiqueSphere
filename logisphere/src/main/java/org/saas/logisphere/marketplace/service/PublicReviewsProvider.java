package org.saas.logisphere.marketplace.service;

import org.saas.logisphere.marketplace.dto.PublicReview;

import java.util.List;
import java.util.UUID;

/**
 * Point d'extension implémenté par le module review : derniers avis <b>approuvés</b> d'un transporteur.
 * Même raison que {@link FleetCapabilitiesProvider} : le module review dépend déjà, indirectement, de la
 * marketplace ; c'est lui qui fournit les avis, sans que la marketplace dépende de lui.
 */
public interface PublicReviewsProvider {

    /** Avis APPROVED du transporteur (carrier.id), du plus récent au plus ancien, au plus {@code limit}. */
    List<PublicReview> latestApproved(UUID carrierId, int limit);
}
