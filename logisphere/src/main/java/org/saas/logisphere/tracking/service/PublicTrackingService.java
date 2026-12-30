package org.saas.logisphere.tracking.service;

import org.saas.logisphere.shipment.service.ShipmentService;
import org.saas.logisphere.tracking.dto.PublicTrackingSummary;
import org.saas.logisphere.tracking.infrastructure.entity.TrackingEventType;
import org.saas.logisphere.tracking.infrastructure.repository.TrackingEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;
import java.util.Set;

@Service
public class PublicTrackingService {
    private final ShipmentService shipments;
    private final TrackingEventRepository events;
    PublicTrackingService(ShipmentService shipments, TrackingEventRepository events) {
        this.shipments = shipments;
        this.events = events;
    }
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<PublicTrackingSummary> lookup(String trackingNumber) {
        return shipments.publicTracking(trackingNumber).map(s -> {
            // Only actual pickup/delivery events attest an endpoint city. No route planning or GPS inference.
            var city = events.findFirstByShipmentIdAndEventTypeInOrderByOccurredAtDescReceivedAtDescIdDesc(s.id(),
                    Set.of(TrackingEventType.SCAN_PICKUP, TrackingEventType.DELIVERED))
                    .map(e -> CustomerTrackingService.stageCity(s, e.getEventType())).orElse(null);
            return new PublicTrackingSummary(s.status(), city, s.estimatedDeliveryAt());
        });
    }
}
