package org.saas.logisphere.tracking.infrastructure.repository;

import org.saas.logisphere.tracking.infrastructure.entity.TrackingEvent;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface TrackingEventRepository extends JpaRepository<TrackingEvent, UUID> {

    boolean existsByIdempotencyKey(String idempotencyKey);

    List<TrackingEvent> findAllByShipmentIdOrderByOccurredAtAsc(UUID shipmentId);
}
