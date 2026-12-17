package org.saas.logisphere.customer.infrastructure.repository;

import org.saas.logisphere.customer.infrastructure.entity.ShipmentRequest;
import org.saas.logisphere.customer.infrastructure.entity.ShipmentRequestStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Demandes d'expédition B2B : toutes les requêtes sont filtrées par organisation (404 hors périmètre). */
public interface ShipmentRequestRepository extends JpaRepository<ShipmentRequest, UUID> {

    Optional<ShipmentRequest> findByOrganizationIdAndId(UUID organizationId, UUID id);

    /**
     * Verrouille ({@code SELECT ... FOR UPDATE}) les demandes à réserver, <b>toujours triées par identifiant</b> :
     * deux réservations concurrentes de lots qui se recouvrent prennent leurs verrous dans le même ordre, ce qui
     * exclut l'interblocage ; la seconde attend (3 s maximum) puis voit les demandes déjà BOOKED (409).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))
    @Query("""
            select r from ShipmentRequest r
            where r.organizationId = :organizationId and r.id in :ids
            order by r.id
            """)
    List<ShipmentRequest> lockAllForBooking(@Param("organizationId") UUID organizationId,
                                            @Param("ids") Collection<UUID> ids);

    List<ShipmentRequest> findAllByOrganizationIdAndIdIn(UUID organizationId, Collection<UUID> ids);

    Optional<ShipmentRequest> findByOrganizationIdAndOrderReference(UUID organizationId, String orderReference);

    Optional<ShipmentRequest> findByOrganizationIdAndIdempotencyKey(UUID organizationId, String idempotencyKey);

    /** Références déjà importées parmi celles d'un fichier (idempotence de l'import, US-B2B-04 CA5). */
    @Query("""
            select r.orderReference from ShipmentRequest r
            where r.organizationId = :organizationId and r.orderReference in :references
            """)
    List<String> findExistingReferences(@Param("organizationId") UUID organizationId,
                                        @Param("references") Collection<String> references);

    @Query("""
            select r from ShipmentRequest r
            where r.organizationId = :organizationId
              and (:status is null or r.status = :status)
              and (:batchId is null or r.batchId = :batchId)
              and (:search = '' or lower(r.orderReference) like concat('%', :search, '%')
                   or lower(r.recipientName) like concat('%', :search, '%')
                   or lower(r.city) like concat('%', :search, '%'))
            order by r.createdAt desc
            """)
    Page<ShipmentRequest> search(@Param("organizationId") UUID organizationId,
                                 @Param("status") ShipmentRequestStatus status,
                                 @Param("batchId") UUID batchId,
                                 @Param("search") String search, Pageable pageable);

    /** Demandes d'une période (tableau de bord et export, US-B2B-11). */
    List<ShipmentRequest> findAllByOrganizationIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtAsc(
            UUID organizationId, Instant from, Instant to);
}
