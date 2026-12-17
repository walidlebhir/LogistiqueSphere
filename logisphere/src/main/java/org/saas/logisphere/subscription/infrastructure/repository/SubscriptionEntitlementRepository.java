package org.saas.logisphere.subscription.infrastructure.repository;

import org.saas.logisphere.subscription.infrastructure.entity.SubscriptionEntitlement;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface SubscriptionEntitlementRepository extends JpaRepository<SubscriptionEntitlement, UUID> {

    Optional<SubscriptionEntitlement> findFirstByTenantIdOrderByEntitlementVersionDesc(UUID tenantId);
}
