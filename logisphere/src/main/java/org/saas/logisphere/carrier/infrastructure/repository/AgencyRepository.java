package org.saas.logisphere.carrier.infrastructure.repository;

import jakarta.persistence.LockModeType;
import org.saas.logisphere.carrier.infrastructure.entity.Agency;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AgencyRepository extends JpaRepository<Agency, UUID> {

    List<Agency> findAllByTenantIdOrderByNameAsc(UUID tenantId);

    Optional<Agency> findByIdAndTenantId(UUID id, UUID tenantId);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select a from Agency a where a.tenantId = :tenantId and a.id = :id")
    Optional<Agency> lockByTenantIdAndId(@Param("tenantId") UUID tenantId, @Param("id") UUID id);

    boolean existsByTenantIdAndCode(UUID tenantId, String code);
}
