package org.saas.logisphere.fleet.infrastructure.repository;

import org.saas.logisphere.fleet.dto.VehicleStatus;
import org.saas.logisphere.fleet.dto.VehicleType;
import org.saas.logisphere.fleet.infrastructure.entity.Vehicle;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Véhicules : toutes les méthodes utilisées par le service prennent le {@code tenantId} (RG-TR-10/12).
 * Un véhicule d'un autre tenant est donc « introuvable » (404), jamais « interdit ».
 */
public interface VehicleRepository extends JpaRepository<Vehicle, UUID> {

    Optional<Vehicle> findByTenantIdAndId(UUID tenantId, UUID id);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vehicle v where v.tenantId = :tenantId and v.id = :id")
    Optional<Vehicle> lockByTenantIdAndId(@Param("tenantId") UUID tenantId, @Param("id") UUID id);

    boolean existsByTenantIdAndPlateNumber(UUID tenantId, String plateNumber);

    List<Vehicle> findAllByTenantIdAndStatus(UUID tenantId, VehicleStatus status);

    List<Vehicle> findAllByTenantIdAndIdIn(UUID tenantId, java.util.Collection<UUID> ids);

    /** Véhicules non archivés de plusieurs tenants (capacités agrégées de la marketplace publique). */
    List<Vehicle> findAllByTenantIdInAndArchivedAtIsNull(java.util.Collection<UUID> tenantIds);

    /** Liste filtrable (chaque filtre nul est ignoré) ; les véhicules archivés sont exclus sauf demande. */
    @Query("""
            select v from Vehicle v
            where v.tenantId = :tenantId
              and (:status is null or v.status = :status)
              and (:type is null or v.type = :type)
              and (:agencyId is null or v.agencyId = :agencyId)
              and (:includeArchived = true or v.archivedAt is null)
              and (:search is null or lower(v.plateNumber) like :search or lower(coalesce(v.label, '')) like :search)
            """)
    Page<Vehicle> search(@Param("tenantId") UUID tenantId, @Param("status") VehicleStatus status,
                         @Param("type") VehicleType type, @Param("agencyId") UUID agencyId,
                         @Param("includeArchived") boolean includeArchived, @Param("search") String search,
                         Pageable pageable);

    /** Véhicules actifs dont l'assurance ou le contrôle technique expire au plus tard à {@code limit} (alertes J-30). */
    @Query("""
            select v from Vehicle v
            where v.tenantId = :tenantId and v.archivedAt is null
              and (v.insuranceExpiry <= :limit or v.inspectionExpiry <= :limit)
            order by v.plateNumber
            """)
    List<Vehicle> findWithDocumentsExpiringBefore(@Param("tenantId") UUID tenantId, @Param("limit") LocalDate limit);

    /**
     * Traitement quotidien (tous tenants, job système) : véhicules disponibles dont un document est expiré.
     * Seule requête sans filtre tenant : elle est réservée au job et chaque véhicule garde son tenant_id.
     */
    @Query("""
            select v from Vehicle v
            where v.archivedAt is null
              and v.status = org.saas.logisphere.fleet.dto.VehicleStatus.AVAILABLE
              and (v.insuranceExpiry < :today or v.inspectionExpiry < :today)
            """)
    List<Vehicle> findAvailableWithExpiredDocuments(@Param("today") LocalDate today);

    /** Comptage par statut pour le tableau de bord (véhicules non archivés). */
    @Query("""
            select v.status as status, count(v) as total from Vehicle v
            where v.tenantId = :tenantId and v.archivedAt is null
            group by v.status
            """)
    List<StatusCount> countByStatus(@Param("tenantId") UUID tenantId);

    /** Projection d'un comptage par statut. */
    interface StatusCount {
        VehicleStatus getStatus();

        long getTotal();
    }
}
