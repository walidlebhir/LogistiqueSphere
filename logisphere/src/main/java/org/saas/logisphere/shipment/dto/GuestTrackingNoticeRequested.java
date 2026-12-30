package org.saas.logisphere.shipment.dto;
import java.time.Instant;
import java.util.UUID;
/** Confidential contact, but never a bearer token. Synchronously persisted with shipment creation. */
public record GuestTrackingNoticeRequested(UUID tenantId, UUID shipmentId, String recipientPhone, Instant occurredAt) {
    @Override public String toString() { return "GuestTrackingNoticeRequested[shipmentId=" + shipmentId + "]"; }
}
