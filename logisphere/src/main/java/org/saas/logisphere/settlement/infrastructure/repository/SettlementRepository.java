package org.saas.logisphere.settlement.infrastructure.repository;

import org.saas.logisphere.settlement.infrastructure.entity.Settlement;
import org.saas.logisphere.settlement.infrastructure.entity.SettlementStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SettlementRepository extends JpaRepository<Settlement, UUID> {

    List<Settlement> findAllByTenantIdAndStatus(UUID tenantId, SettlementStatus status);
}
