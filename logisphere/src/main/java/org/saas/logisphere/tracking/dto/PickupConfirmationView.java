package org.saas.logisphere.tracking.dto;

import java.time.Instant;
import java.util.UUID;

public record PickupConfirmationView(UUID trackingEventId, UUID missionId, UUID shipmentId, UUID parcelId,
        String missionStatus, String shipmentStatus, Instant occurredAt, Instant receivedAt) {}
