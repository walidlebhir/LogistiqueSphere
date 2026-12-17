package org.saas.logisphere.externalintegration.infrastructure.repository;

import org.saas.logisphere.externalintegration.infrastructure.entity.WebhookSubscription;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface WebhookSubscriptionRepository extends JpaRepository<WebhookSubscription, UUID> {

    List<WebhookSubscription> findAllByTenantIdAndActiveTrue(UUID tenantId);
}
