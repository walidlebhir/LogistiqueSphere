package org.saas.logisphere.carrier.infrastructure.repository;

import org.saas.logisphere.carrier.infrastructure.entity.Hub;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HubRepository extends JpaRepository<Hub, UUID> {

    List<Hub> findAllByTenantIdOrderByNameAsc(UUID tenantId);

    Optional<Hub> findByIdAndTenantId(UUID id, UUID tenantId);

    boolean existsByTenantIdAndCode(UUID tenantId, String code);
}
