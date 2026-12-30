package org.saas.logisphere.shipment.dto;
import java.time.Instant;
/** A bearer secret returned only to the authorized sender; never log the value. */
public record GuestTrackingLinkView(boolean revoked, boolean active, Instant expiresAt, String url) {
    @Override public String toString() { return "GuestTrackingLinkView[revoked=" + revoked + ", active=" + active + "]"; }
}
