package org.saas.logisphere.shipment.infrastructure.repository;

import org.saas.logisphere.shipment.infrastructure.entity.Shipment;
import org.saas.logisphere.shipment.dto.PickupPlanningView;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShipmentRepository extends JpaRepository<Shipment, UUID> {

    Optional<Shipment> findByTrackingNumber(String trackingNumber);

    boolean existsByTenantIdAndBookingIdAndTrackingNumber(UUID tenantId, UUID bookingId, String trackingNumber);

    Optional<Shipment> findByTenantIdAndId(UUID tenantId, UUID id);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Shipment s where s.tenantId = :tenantId and s.id = :id")
    Optional<Shipment> lockByTenantIdAndId(@Param("tenantId") UUID tenantId, @Param("id") UUID id);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Shipment s where s.tenantId = :tenantId and s.bookingId = :bookingId and s.trackingNumber = :tracking")
    Optional<Shipment> lockForLabel(@Param("tenantId") UUID tenantId, @Param("bookingId") UUID bookingId,
                                    @Param("tracking") String tracking);

    @Query("select s.id from Shipment s join s.parcels p where s.tenantId = :tenantId and p.id = :parcelId")
    Optional<UUID> findIdByTenantAndParcel(@Param("tenantId") UUID tenantId, @Param("parcelId") UUID parcelId);

    String PICKUP_PLANNING_FILTER = """
            from Shipment s join s.parcels p
            where s.tenantId = :tenantId and s.pickupPlanningEligible = true
              and (:agencyId is null or s.agencyId = :agencyId)
              and (:status is null or cast(s.status as String) = :status)
              and (:unassigned = false or s.agencyId is null)
              and (:zone = '' or locate(lower(:zone), lower(s.originCity)) > 0)
              and (:offer = '' or locate(lower(:offer), lower(s.offerName)) > 0)
              and (cast(:fromInclusive as Instant) is null or coalesce(s.pickupSlotStart, s.createdAt) >= :fromInclusive)
              and (cast(:toExclusive as Instant) is null or coalesce(s.pickupSlotStart, s.createdAt) < :toExclusive)
              and s.status in (org.saas.logisphere.shipment.infrastructure.entity.ShipmentStatus.CREATED,
                               org.saas.logisphere.shipment.infrastructure.entity.ShipmentStatus.READY_FOR_PICKUP)
              and p.status in (org.saas.logisphere.shipment.infrastructure.entity.ShipmentStatus.CREATED,
                               org.saas.logisphere.shipment.infrastructure.entity.ShipmentStatus.READY_FOR_PICKUP)
              and size(s.parcels) = 1 and not array_contains(:activeParcelIds, p.id)
            """;

    /** Projection paginée directement en base, avec un seul paramètre tableau pour toutes les exclusions. */
    @Query(value = """
            select new org.saas.logisphere.shipment.dto.PickupPlanningView(
                s.id, p.id, s.trackingNumber, p.barcode, cast(s.status as String), s.agencyId,
                s.offerId, s.offerName, s.pickupServiceType, s.originCity, s.destinationCity, s.originAddressId,
                s.destinationAddressId, p.weightKg, s.pickupSlotStart, s.pickupSlotEnd, s.createdAt, s.version)
            """ + PICKUP_PLANNING_FILTER + " order by case when s.pickupServiceType = 'EXPRESS' then 0 else 1 end, s.createdAt, s.id",
            countQuery = "select count(s) " + PICKUP_PLANNING_FILTER)
    Page<PickupPlanningView> findPickupPlanning(@Param("tenantId") UUID tenantId, @Param("agencyId") UUID agencyId,
                                                @Param("activeParcelIds") UUID[] activeParcelIds,
                                                @Param("status") String status, @Param("unassigned") boolean unassigned,
                                                @Param("zone") String zone, @Param("offer") String offer,
                                                @Param("fromInclusive") Instant fromInclusive,
                                                @Param("toExclusive") Instant toExclusive, Pageable pageable);

    @Query(value = """
            select new org.saas.logisphere.shipment.dto.ShipmentOperationsSummary(s.id, s.trackingNumber,
                cast(s.status as String), s.agencyId, s.originCity, s.destinationCity,
                size(s.parcels), s.createdAt, s.updatedAt)
            from Shipment s
            where s.tenantId = :tenantId and (:agencyId is null or s.agencyId = :agencyId)
              and (:tracking = '' or locate(lower(:tracking), lower(s.trackingNumber)) > 0)
            order by s.createdAt desc, s.id
            """,
            countQuery = """
            select count(s) from Shipment s
            where s.tenantId = :tenantId and (:agencyId is null or s.agencyId = :agencyId)
              and (:tracking = '' or locate(lower(:tracking), lower(s.trackingNumber)) > 0)
            """)
    Page<org.saas.logisphere.shipment.dto.ShipmentOperationsSummary> findOperations(
            @Param("tenantId") UUID tenantId, @Param("agencyId") UUID agencyId, @Param("tracking") String tracking, Pageable page);

    /** Vrai si l'expédition existe et concerne ce transporteur (contrôle d'appartenance au tenant). */
    boolean existsByIdAndTenantId(UUID id, UUID tenantId);

    /** Suivi public du destinataire invité, par jeton non devinable. */
    Optional<Shipment> findByGuestTrackingToken(String guestTrackingToken);

    List<Shipment> findAllByBookingId(UUID bookingId);
}
