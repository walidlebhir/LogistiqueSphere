package org.saas.logisphere.driver.infrastructure.repository;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.saas.logisphere.driver.dto.DriverAvailability;
import org.saas.logisphere.driver.infrastructure.entity.Driver;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Chauffeurs : méthodes toujours filtrées par tenant (donnée privée, RG-TR-10). */
public interface DriverRepository extends JpaRepository<Driver, UUID> {

    Optional<Driver> findByEmployeeId(UUID employeeId);

    Optional<Driver> findByTenantIdAndId(UUID tenantId, UUID id);

    Optional<Driver> findByTenantIdAndEmployeeId(UUID tenantId, UUID employeeId);

    List<Driver> findAllByTenantIdAndAvailability(UUID tenantId, DriverAvailability availability);

    List<Driver> findAllByTenantId(UUID tenantId);

    List<Driver> findAllByTenantIdAndIdIn(UUID tenantId, Collection<UUID> ids);

    /**
     * Verrou pessimiste du chauffeur pendant une affectation (skill transactions-concurrence) : deux dispatchers
     * qui affectent le même chauffeur en même temps sont sérialisés, le second voit l'affectation du premier.
     * Délai d'attente borné à 3 s.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))
    @Query("select d from Driver d where d.tenantId = :tenantId and d.id = :id")
    Optional<Driver> lockByTenantIdAndId(@Param("tenantId") UUID tenantId, @Param("id") UUID id);

    /** Permis expirant au plus tard à {@code limit} (alertes J-30, US-FLT-06). */
    @Query("select d from Driver d where d.tenantId = :tenantId and d.licenseExpiry <= :limit order by d.licenseExpiry")
    List<Driver> findWithLicenseExpiringBefore(@Param("tenantId") UUID tenantId, @Param("limit") LocalDate limit);
}
