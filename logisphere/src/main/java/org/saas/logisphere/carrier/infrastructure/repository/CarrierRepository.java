package org.saas.logisphere.carrier.infrastructure.repository;

import org.saas.logisphere.carrier.infrastructure.entity.Carrier;
import org.saas.logisphere.carrier.infrastructure.entity.MarketplaceStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CarrierRepository extends JpaRepository<Carrier, UUID> {

    Optional<Carrier> findByTenantId(UUID tenantId);

    List<Carrier> findAllByMarketplaceStatus(MarketplaceStatus status);
}
