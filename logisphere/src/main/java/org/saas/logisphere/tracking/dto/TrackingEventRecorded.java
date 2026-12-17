package org.saas.logisphere.tracking.dto;

import java.time.Instant;
import java.util.UUID;

/** Un événement de suivi a été enregistré (non dupliqué). */
public record TrackingEventRecorded(UUID trackingEventId, UUID shipmentId, String eventType, Instant occurredAt) {
}
