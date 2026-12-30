package org.saas.logisphere.tracking.dto;
import java.time.Instant;
import java.util.UUID;
/** Private intra-process event: notification module persists a guest-recipient outbox request. */
public record DeliveryRecipientNotification(UUID trackingEventId, UUID tenantId, UUID shipmentId,
        UUID recipientAddressId, String recipientPhone, String trackingNumber, String templateCode, Instant occurredAt) {}
