package org.saas.logisphere.tracking.dto;

import java.time.Instant;
import java.util.UUID;

/** Stable response for the single load fact; it never claims a delivery has been completed. */
public record DeliveryLoadView(UUID trackingEventId, UUID missionId, UUID shipmentId, UUID parcelId,
        String missionStatus, String shipmentStatus, Instant occurredAt, Instant receivedAt) {}
