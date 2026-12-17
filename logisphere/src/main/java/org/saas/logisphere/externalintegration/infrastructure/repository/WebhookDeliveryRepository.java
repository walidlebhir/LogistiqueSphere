package org.saas.logisphere.externalintegration.infrastructure.repository;

import org.saas.logisphere.externalintegration.infrastructure.entity.WebhookDelivery;
import org.saas.logisphere.externalintegration.infrastructure.entity.DeliveryStatus;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface WebhookDeliveryRepository extends JpaRepository<WebhookDelivery, UUID> {

    List<WebhookDelivery> findTop100ByStatusOrderByCreatedAtAsc(DeliveryStatus status);
}
