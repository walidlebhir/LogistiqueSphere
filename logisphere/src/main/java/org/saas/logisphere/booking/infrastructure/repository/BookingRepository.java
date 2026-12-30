package org.saas.logisphere.booking.infrastructure.repository;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.saas.logisphere.booking.infrastructure.entity.Booking;
import org.saas.logisphere.booking.infrastructure.entity.BookingStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Réservations (données partagées client / transporteur) : chaque accès passe par une clé de propriétaire
 * ({@code tenantId} pour le transporteur, {@code organizationId} pour le client professionnel). Un identifiant hors
 * périmètre renvoie 404 (RG-TR-12).
 */
public interface BookingRepository extends JpaRepository<Booking, UUID> {

    Optional<Booking> findByReference(String reference);

    /** Création idempotente : retrouve la réservation déjà créée pour cette clé. */
    Optional<Booking> findByCustomerIdAndIdempotencyKey(UUID customerId, String idempotencyKey);

    Optional<Booking> findByTenantIdAndId(UUID tenantId, UUID id);

    Optional<Booking> findByOrganizationIdAndId(UUID organizationId, UUID id);

    Optional<Booking> findByCustomerIdAndOrganizationIdIsNullAndId(UUID customerId, UUID id);

    Page<Booking> findAllByOrganizationIdAndStatusAndTrackingNumberIsNotNull(UUID organizationId, BookingStatus status, Pageable page);
    Page<Booking> findAllByCustomerIdAndOrganizationIdIsNullAndStatusAndTrackingNumberIsNotNull(UUID customerId, BookingStatus status, Pageable page);

    /** File du transporteur, paginée (index ix_booking_tenant_status ou ix_booking_tenant_pending_due). */
    Page<Booking> findAllByTenantIdAndStatus(UUID tenantId, BookingStatus status, Pageable pageable);

    Page<Booking> findAllByTenantId(UUID tenantId, Pageable pageable);

    /** Réservations d'une organisation cliente (index ix_booking_organization). */
    @Query("""
            select b from Booking b
            where b.organizationId = :organizationId and (:status is null or b.status = :status)
            """)
    Page<Booking> findForOrganization(@Param("organizationId") UUID organizationId,
                                      @Param("status") BookingStatus status, Pageable pageable);

    /**
     * Verrouille des réservations du transporteur triées par identifiant (acceptation en lot) : ordre de verrouillage
     * constant, donc pas d'interblocage entre deux lots qui se recouvrent.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))
    @Query("select b from Booking b where b.tenantId = :tenantId and b.id in :ids order by b.id")
    List<Booking> lockAllByTenant(@Param("tenantId") UUID tenantId, @Param("ids") Collection<UUID> ids);

    /**
     * Demandes dont l'échéance de réponse est passée (job de refus automatique, US-ADM-06 CA2).
     * {@code FOR UPDATE SKIP LOCKED} : une demande en cours de traitement par le commercial (ou par une autre
     * instance du job) est sautée au lieu d'être attendue ; index partiel ix_booking_pending_due.
     */
    @Query(value = """
            select * from booking.booking
            where status = 'PENDING_ACCEPTANCE' and acceptance_due_at <= :now
            order by acceptance_due_at
            limit :limit
            for update skip locked
            """, nativeQuery = true)
    List<Booking> lockOverdue(@Param("now") Instant now, @Param("limit") int limit);
}
