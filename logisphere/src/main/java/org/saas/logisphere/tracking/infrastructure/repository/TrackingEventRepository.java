package org.saas.logisphere.tracking.infrastructure.repository;

import org.saas.logisphere.tracking.infrastructure.entity.TrackingEvent;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface TrackingEventRepository extends JpaRepository<TrackingEvent, UUID> {

    java.util.Optional<TrackingEvent> findByIdempotencyKey(String idempotencyKey);

    boolean existsByIdempotencyKey(String idempotencyKey);

    List<TrackingEvent> findAllByShipmentIdOrderByOccurredAtAscReceivedAtAscIdAsc(UUID shipmentId);
    List<TrackingEvent> findAllByShipmentIdOrderByOccurredAtAsc(UUID shipmentId);
    java.util.Optional<TrackingEvent> findFirstByShipmentIdAndEventTypeInOrderByOccurredAtDescReceivedAtDescIdDesc(UUID shipmentId,
            java.util.Collection<org.saas.logisphere.tracking.infrastructure.entity.TrackingEventType> types);
    List<TrackingEvent> findAllByShipmentIdAndEventTypeInOrderByOccurredAtAscReceivedAtAscIdAsc(UUID shipmentId,
            java.util.Collection<org.saas.logisphere.tracking.infrastructure.entity.TrackingEventType> types);
}
