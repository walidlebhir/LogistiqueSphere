package org.saas.logisphere.marketplace.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Carte d'un transporteur dans la liste de la marketplace (US-VIS-02 CA2). Uniquement des données publiques :
 * ni identifiant de tenant, ni flotte détaillée, ni employés, ni tarifs internes (US-VIS-03 CA2).
 *
 * @param id            identifiant public du transporteur (carrier.id)
 * @param summary       début de la description (220 caractères au plus)
 * @param cities        villes / régions desservies (zones non exclues)
 * @param serviceTypes  types de service des offres publiées
 * @param minDays       délai minimal annoncé parmi les offres publiées (jours)
 * @param maxDays       délai maximal annoncé parmi les offres publiées (jours)
 * @param vehicleTypes  catégories de véhicules opérationnels (MOTORBIKE, VAN, TRUCK, SEMI_TRAILER), sans détail
 * @param offerCount    nombre d'offres publiées
 */
public record PublicCarrierCard(UUID id, String displayName, String logoUrl, String summary, BigDecimal ratingAvg,
                                int ratingCount, List<String> cities, List<String> serviceTypes, boolean homePickup,
                                boolean relayDropoff, boolean cod, Integer minDays, Integer maxDays,
                                List<String> vehicleTypes, int offerCount) {
}
