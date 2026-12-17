package org.saas.logisphere.booking.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * La réservation a été annulée ou refusée.
 *
 * @param status REJECTED ou CANCELLED
 */
public record BookingCancelled(UUID bookingId, UUID tenantId, String reason, Instant occurredAt, String status) {
}
