package org.saas.logisphere.dispatch.dto;
import java.time.Instant;
import java.util.UUID;
/** Dispatcher-only projection; evidence remains a private reference. */
public record DeliveryFailureView(UUID missionId, Long version, UUID shipmentId, UUID parcelId, UUID agencyId,
        String trackingNumber, Instant failedAt, String reason, String comment, UUID photoId,
        long attempts, int maxAttempts, boolean activeRetry, boolean decisionRequired, boolean canRetry) {}
