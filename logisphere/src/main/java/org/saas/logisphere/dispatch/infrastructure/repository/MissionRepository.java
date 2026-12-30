package org.saas.logisphere.dispatch.infrastructure.repository;

import org.saas.logisphere.dispatch.dto.MissionStatus;
import org.saas.logisphere.dispatch.dto.MissionType;
import org.saas.logisphere.dispatch.infrastructure.entity.Mission;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Missions, toujours interrogées dans le périmètre d'un tenant (RG-TR-10/12). */
public interface MissionRepository extends JpaRepository<Mission, UUID> {

    @EntityGraph(attributePaths = "assignments")
    Optional<Mission> findByIdAndTenantId(UUID id, UUID tenantId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Mission m where m.id = :id and m.tenantId = :tenantId")
    Optional<Mission> lockByIdAndTenantId(@Param("id") UUID id, @Param("tenantId") UUID tenantId);

    List<Mission> findAllByTenantIdAndScheduledDate(UUID tenantId, LocalDate scheduledDate);

    /**
     * Liste filtrable sur une période [from, to] ; {@code agencyId} non nul restreint au périmètre d'un dispatcher (RG-DSP-06).
     * Tri : date, ordre de tournée, création.
     */
    @Query(value = """
            select m from Mission m
            where m.tenantId = :tenantId
              and m.scheduledDate >= :from
              and m.scheduledDate <= :to
              and (:status is null or m.status = :status)
              and (:type is null or m.type = :type)
              and (:agencyId is null or m.agencyId = :agencyId)
            order by m.scheduledDate, m.routeOrder nulls last, m.createdAt
            """,
            countQuery = """
            select count(m) from Mission m
            where m.tenantId = :tenantId
              and m.scheduledDate >= :from
              and m.scheduledDate <= :to
              and (:status is null or m.status = :status)
              and (:type is null or m.type = :type)
              and (:agencyId is null or m.agencyId = :agencyId)
            """)
    Page<Mission> search(@Param("tenantId") UUID tenantId, @Param("from") LocalDate from, @Param("to") LocalDate to,
                         @Param("status") MissionStatus status, @Param("type") MissionType type,
                         @Param("agencyId") UUID agencyId, Pageable pageable);

    /**
     * Missions non terminées du même jour où le chauffeur ou le véhicule a déjà une affectation active
     * (PROPOSED ou ACCEPTED). Le service vérifie ensuite le chevauchement des créneaux (RG-DSP-02).
     */
    @Query("""
            select distinct m from Mission m join m.assignments a
            where m.tenantId = :tenantId and m.scheduledDate = :day and m.id <> :excludedMissionId
              and m.status in (org.saas.logisphere.dispatch.dto.MissionStatus.PLANNED,
                               org.saas.logisphere.dispatch.dto.MissionStatus.ASSIGNED,
                               org.saas.logisphere.dispatch.dto.MissionStatus.IN_PROGRESS)
              and a.status in (org.saas.logisphere.dispatch.dto.AssignmentStatus.PROPOSED,
                               org.saas.logisphere.dispatch.dto.AssignmentStatus.ACCEPTED)
              and (a.driverId = :driverId or a.vehicleId = :vehicleId)
            """)
    List<Mission> findConflictingMissions(@Param("tenantId") UUID tenantId, @Param("day") LocalDate day,
                                          @Param("driverId") UUID driverId, @Param("vehicleId") UUID vehicleId,
                                          @Param("excludedMissionId") UUID excludedMissionId);

    /**
     * Missions d'un chauffeur (affectation active ou passée acceptée) sur une période : « mes missions » (US-DRV-03).
     */
    @Query("""
            select distinct m from Mission m join m.assignments a
            where m.tenantId = :tenantId and a.driverId = :driverId
              and a.status in (org.saas.logisphere.dispatch.dto.AssignmentStatus.PROPOSED,
                               org.saas.logisphere.dispatch.dto.AssignmentStatus.ACCEPTED)
              and m.scheduledDate between :from and :to
            order by m.scheduledDate, m.routeOrder nulls last
            """)
    List<Mission> findForDriver(@Param("tenantId") UUID tenantId, @Param("driverId") UUID driverId,
                                @Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Comptage par statut pour une journée (tableau de bord). */
    @Query("""
            select m.status as status, count(m) as total from Mission m
            where m.tenantId = :tenantId and m.scheduledDate = :day
              and (:agencyId is null or m.agencyId = :agencyId)
            group by m.status
            """)
    List<StatusCount> countByStatusOnDay(@Param("tenantId") UUID tenantId, @Param("day") LocalDate day,
                                         @Param("agencyId") UUID agencyId);

    /** Missions planifiées sans affectation active jusqu'à une date (« travail à planifier », US-DSP-01). */
    @Query("""
            select count(m) from Mission m
            where m.tenantId = :tenantId and m.status = org.saas.logisphere.dispatch.dto.MissionStatus.PLANNED
              and m.scheduledDate <= :until
              and (:agencyId is null or m.agencyId = :agencyId)
              and not exists (select a.id from Mission m2 join m2.assignments a
                              where m2.id = m.id
                                and a.status = org.saas.logisphere.dispatch.dto.AssignmentStatus.PROPOSED)
            """)
    long countToPlan(@Param("tenantId") UUID tenantId, @Param("until") LocalDate until, @Param("agencyId") UUID agencyId);

    /** Autres missions en cours du chauffeur (pour ne le rendre disponible qu'à la fin de la dernière). */
    @Query("""
            select count(m) from Mission m join m.assignments a
            where m.tenantId = :tenantId and a.driverId = :driverId and m.id <> :excludedMissionId
              and a.status = org.saas.logisphere.dispatch.dto.AssignmentStatus.ACCEPTED
              and m.status = org.saas.logisphere.dispatch.dto.MissionStatus.IN_PROGRESS
            """)
    long countOtherInProgressForDriver(@Param("tenantId") UUID tenantId, @Param("driverId") UUID driverId,
                                       @Param("excludedMissionId") UUID excludedMissionId);

    /** Colis réservés par une collecte active du tenant, indépendamment du périmètre d'agence. */
    @Query("""
            select distinct p.parcelId from Mission m join m.parcels p
            where m.tenantId = :tenantId
              and m.type = org.saas.logisphere.dispatch.dto.MissionType.PICKUP
              and m.status in (org.saas.logisphere.dispatch.dto.MissionStatus.PLANNED,
                               org.saas.logisphere.dispatch.dto.MissionStatus.ASSIGNED,
                               org.saas.logisphere.dispatch.dto.MissionStatus.IN_PROGRESS)
            """)
    List<UUID> activePickupParcelIds(@Param("tenantId") UUID tenantId);

    @EntityGraph(attributePaths = "assignments")
    @Query("""
            select distinct m from Mission m
            where m.tenantId = :tenantId and (:agencyId is null or m.agencyId = :agencyId)
              and (m.transportLegId in :legIds or exists (select x.id from Mission x join x.parcels p
                  where x.id = m.id and p.parcelId in :parcelIds))
            order by m.scheduledDate, m.createdAt, m.id
            """)
    List<Mission> findShipmentMissions(@Param("tenantId") UUID tenantId, @Param("agencyId") UUID agencyId,
            @Param("parcelIds") List<UUID> parcelIds, @Param("legIds") List<UUID> legIds);

    @Query("""
            select count(m) from Mission m join m.parcels p
            where m.tenantId = :tenantId and p.parcelId = :parcelId
              and m.type = org.saas.logisphere.dispatch.dto.MissionType.DELIVERY
              and m.status in (org.saas.logisphere.dispatch.dto.MissionStatus.PLANNED,
                               org.saas.logisphere.dispatch.dto.MissionStatus.ASSIGNED,
                               org.saas.logisphere.dispatch.dto.MissionStatus.IN_PROGRESS)
            """)
    long activeDeliveryCount(@Param("tenantId") UUID tenantId, @Param("parcelId") UUID parcelId);

    @Query("""
            select count(m) from Mission m join m.parcels p
            where m.tenantId = :tenantId and p.parcelId = :parcelId
              and m.type = org.saas.logisphere.dispatch.dto.MissionType.DELIVERY
              and m.deliveryDepartedAt is not null
            """)
    long executedDeliveryCount(@Param("tenantId") UUID tenantId, @Param("parcelId") UUID parcelId);

    @Query("""
            select m from Mission m join m.parcels p
            where m.tenantId = :tenantId and (:agencyId is null or m.agencyId = :agencyId)
              and m.type = org.saas.logisphere.dispatch.dto.MissionType.DELIVERY
              and m.status = org.saas.logisphere.dispatch.dto.MissionStatus.FAILED
              and m.deliveryFailedAt is not null
              and not exists (select n.id from Mission n join n.parcels np
                  where n.tenantId = m.tenantId and np.parcelId = p.parcelId
                    and n.type = org.saas.logisphere.dispatch.dto.MissionType.DELIVERY
                    and n.deliveryDepartedAt > m.deliveryDepartedAt)
            order by m.deliveryFailedAt desc, m.id
            """)
    Page<Mission> deliveryFailures(@Param("tenantId") UUID tenantId, @Param("agencyId") UUID agencyId, Pageable page);

    @Query("""
            select count(m) from Mission m join m.parcels p
            where m.tenantId = :tenantId and p.parcelId = :parcelId
              and m.type = org.saas.logisphere.dispatch.dto.MissionType.DELIVERY
              and m.deliveryDepartedAt > :departure
            """)
    long laterDeliveryCount(@Param("tenantId") UUID tenantId, @Param("parcelId") UUID parcelId,
            @Param("departure") java.time.Instant departure);

    /** Projection d'un comptage par statut. */
    interface StatusCount {
        MissionStatus getStatus();

        long getTotal();
    }
}
