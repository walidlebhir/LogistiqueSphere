package org.saas.logisphere.marketplace.infrastructure.repository;

import org.saas.logisphere.marketplace.infrastructure.entity.OfferScope;
import org.saas.logisphere.marketplace.infrastructure.entity.OfferStatus;
import org.saas.logisphere.marketplace.infrastructure.entity.ServiceOffer;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Offres de service. Données privées du transporteur tant qu'elles ne sont pas publiées : toute méthode de gestion
 * filtre par {@code tenantId} (404 pour l'offre d'un autre tenant, RG-TR-12).
 */
public interface ServiceOfferRepository extends JpaRepository<ServiceOffer, UUID> {

    List<ServiceOffer> findAllByTenantId(UUID tenantId);

    /** Écran « Mes offres » (index tenant_id, status). Peu d'offres par transporteur : pas de pagination. */
    List<ServiceOffer> findAllByTenantIdOrderByCreatedAtDesc(UUID tenantId);

    Optional<ServiceOffer> findByTenantIdAndId(UUID tenantId, UUID id);

    List<ServiceOffer> findAllByStatusAndScope(OfferStatus status, OfferScope scope);

    /** Offres d'un statut donné pour plusieurs transporteurs (marketplace publique : PUBLISHED uniquement). */
    List<ServiceOffer> findAllByStatusAndCarrierIdInOrderByNameAsc(OfferStatus status, Collection<UUID> carrierIds);

    /** File de modération LogiFlow (US-LFA-05), les plus anciennes d'abord. */
    List<ServiceOffer> findAllByStatusOrderByUpdatedAtAsc(OfferStatus status);

    Optional<ServiceOffer> findByIdAndStatus(UUID id, OfferStatus status);

    /**
     * Verrou d'écriture sur l'offre ({@code SELECT ... FOR UPDATE}, attente bornée à 3 s) : sérialise les créations
     * de grilles d'une même offre pour que le contrôle de non-chevauchement des tranches (US-COM-04 CA2) ne soit pas
     * contourné par deux transactions concurrentes. Un seul verrou par transaction : pas d'interblocage possible.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))
    @Query("select o from ServiceOffer o where o.tenantId = :tenantId and o.id = :id")
    Optional<ServiceOffer> lockByTenantIdAndId(@Param("tenantId") UUID tenantId, @Param("id") UUID id);
}
