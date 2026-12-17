package org.saas.logisphere.carrier.infrastructure.repository;

import org.saas.logisphere.carrier.infrastructure.entity.CoverageZone;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CoverageZoneRepository extends JpaRepository<CoverageZone, UUID> {

    List<CoverageZone> findAllByTenantIdOrderByNameAsc(UUID tenantId);

    Optional<CoverageZone> findByIdAndTenantId(UUID id, UUID tenantId);

    long countByTenantIdAndExcludedFalse(UUID tenantId);

    /** Zones de plusieurs transporteurs en une requête (fiches et liste de la marketplace publique). */
    List<CoverageZone> findAllByTenantIdInOrderByNameAsc(Collection<UUID> tenantIds);
}
