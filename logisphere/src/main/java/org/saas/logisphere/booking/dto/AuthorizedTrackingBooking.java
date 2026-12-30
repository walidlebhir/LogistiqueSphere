package org.saas.logisphere.booking.dto;
import java.util.UUID;
/** Internal access result after checking ownership; no pricing or contact data. */
public record AuthorizedTrackingBooking(UUID bookingId, UUID tenantId, String trackingNumber, String carrierName) {}
