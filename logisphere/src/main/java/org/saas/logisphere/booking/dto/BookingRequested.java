package org.saas.logisphere.booking.dto;

import java.time.Instant;
import java.util.UUID;

/** Nouvelle demande pour le transporteur (notification « Nouvelle demande » au commercial, règles transverses §8). */
public record BookingRequested(UUID bookingId, UUID tenantId, UUID customerId, String reference,
                               Instant acceptanceDueAt, Instant occurredAt) {
}
