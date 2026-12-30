package org.saas.logisphere.tracking.service;

import org.saas.logisphere.shipment.dto.TrackingShipmentSnapshot;
import org.saas.logisphere.shipment.service.ShipmentService;
import org.saas.logisphere.tracking.dto.CustomerShipmentHistory;
import org.saas.logisphere.tracking.infrastructure.entity.TrackingEventType;
import org.saas.logisphere.tracking.infrastructure.repository.TrackingEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

@Service
public class CustomerTrackingService {
    private static final Set<TrackingEventType> VISIBLE_EVENTS = EnumSet.of(TrackingEventType.SCAN_PICKUP,
            TrackingEventType.SCAN_LOAD, TrackingEventType.SCAN_UNLOAD, TrackingEventType.HANDOVER,
            TrackingEventType.OUT_FOR_DELIVERY, TrackingEventType.DELIVERED, TrackingEventType.FAILED,
            TrackingEventType.CUSTOMS, TrackingEventType.EXCEPTION);
    private final ShipmentService shipments;
    private final TrackingEventRepository events;
    CustomerTrackingService(ShipmentService shipments, TrackingEventRepository events) {
        this.shipments = shipments;
        this.events = events;
    }
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CustomerShipmentHistory history(UUID userId, UUID bookingId) {
        var customer = shipments.customerTracking(userId, bookingId);
        var shipment = customer.shipment();
        var timeline = timeline(shipment);
        return new CustomerShipmentHistory(shipment.trackingNumber(), shipment.status(), customer.carrierName(),
                shipment.estimatedDeliveryAt(), customer.parcels(), timeline, customer.deliveryProof());
    }
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public java.util.Optional<org.saas.logisphere.tracking.dto.GuestShipmentHistory> guestHistory(String token) {
        return shipments.guestTracking(token).map(view -> {
            var s = view.shipment();
            return new org.saas.logisphere.tracking.dto.GuestShipmentHistory(s.trackingNumber(), s.status(),
                    view.carrierName(), s.estimatedDeliveryAt(), timeline(s), view.deliveryProof());
        });
    }
    public org.saas.logisphere.shipment.dto.GuestTrackingLinkView guestLink(UUID userId, UUID bookingId) {
        return shipments.guestTrackingLink(userId, bookingId);
    }
    public org.saas.logisphere.shipment.dto.GuestTrackingLinkView revokeGuestLink(UUID userId, UUID bookingId) {
        return shipments.revokeGuestTracking(userId, bookingId);
    }
    private java.util.List<CustomerShipmentHistory.EventView> timeline(TrackingShipmentSnapshot shipment) {
        return events.findAllByShipmentIdAndEventTypeInOrderByOccurredAtAscReceivedAtAscIdAsc(shipment.id(), VISIBLE_EVENTS)
                .stream().map(e -> new CustomerShipmentHistory.EventView(e.getEventType().name(), e.getOccurredAt(),
                        stageCity(shipment, e.getEventType()))).toList();
    }
    // The journal does not record a city for every stage. Only confirmed endpoint facts attest a known city.
    static String stageCity(TrackingShipmentSnapshot shipment, TrackingEventType type) {
        String city = switch (type) {
            case SCAN_PICKUP -> shipment.originCity();
            case DELIVERED -> shipment.destinationCity();
            default -> null;
        };
        return city == null || city.isBlank() ? null : city;
    }
}
