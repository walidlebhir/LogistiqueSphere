package org.saas.logisphere.pricing.infrastructure.repository;

import org.saas.logisphere.pricing.infrastructure.entity.RateCard;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Grilles tarifaires : données privées du transporteur, toujours filtrées par tenant côté gestion. */
public interface RateCardRepository extends JpaRepository<RateCard, UUID> {

    List<RateCard> findAllByServiceOfferId(UUID serviceOfferId);

    /** Écran du commercial (index tenant_id, service_offer_id, valid_from). */
    List<RateCard> findAllByTenantIdAndServiceOfferIdOrderByWeightFromKgAscValidFromAsc(UUID tenantId,
                                                                                         UUID serviceOfferId);

    Optional<RateCard> findByTenantIdAndId(UUID tenantId, UUID id);

    /**
     * Grilles valides un jour donné pour plusieurs offres, en une requête (devis d'un lot ou comparaison
     * d'offres : pas de requête par offre ni par colis). Index ix_rate_card_offer_validity.
     */
    @Query("""
            select c from RateCard c
            where c.serviceOfferId in :offerIds
              and c.validFrom <= :day and (c.validTo is null or c.validTo >= :day)
            """)
    List<RateCard> findValidOn(@Param("offerIds") Collection<UUID> offerIds, @Param("day") LocalDate day);

    /** RG-COM-01 : au moins une grille valide aujourd'hui ou plus tard. */
    @Query("""
            select count(c) > 0 from RateCard c
            where c.tenantId = :tenantId and c.serviceOfferId = :offerId
              and (c.validTo is null or c.validTo >= :day)
            """)
    boolean existsCurrentOrFuture(@Param("tenantId") UUID tenantId, @Param("offerId") UUID offerId,
                                  @Param("day") LocalDate day);
}
