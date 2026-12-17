package org.saas.logisphere.pricing.dto;

import org.saas.logisphere.carrier.dto.ZoneView;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Données de tarification préchargées pour un ensemble d'offres : grilles valides le jour donné et zones des
 * transporteurs. Chargé en <b>deux requêtes</b> quel que soit le nombre d'offres ou de colis à chiffrer, puis réutilisé
 * pour chaque colis (pas de requête par ligne : évite le N+1 d'un lot de 100 demandes).
 */
public record QuotePlan(LocalDate day, Map<UUID, List<RateCardView>> cardsByOffer,
                        Map<UUID, List<ZoneView>> zonesByTenant) {

    public List<RateCardView> cardsOf(UUID offerId) {
        return cardsByOffer.getOrDefault(offerId, List.of());
    }

    public List<ZoneView> zonesOf(UUID tenantId) {
        return zonesByTenant.getOrDefault(tenantId, List.of());
    }
}
