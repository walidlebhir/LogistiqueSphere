package org.saas.logisphere.carrier.infrastructure.repository;

import org.saas.logisphere.carrier.infrastructure.entity.Agency;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AgencyRepository extends JpaRepository<Agency, UUID> {

    List<Agency> findAllByTenantIdOrderByNameAsc(UUID tenantId);

    Optional<Agency> findByIdAndTenantId(UUID id, UUID tenantId);

    boolean existsByTenantIdAndCode(UUID tenantId, String code);
}
