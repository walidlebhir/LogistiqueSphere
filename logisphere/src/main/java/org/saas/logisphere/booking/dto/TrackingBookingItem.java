package org.saas.logisphere.booking.dto;
import java.time.Instant;
import java.util.UUID;
/** Minimal customer list item; contains no addresses, prices or payment information. */
public record TrackingBookingItem(UUID bookingId, String trackingNumber, String carrierName, Instant confirmedAt) {}
