package org.saas.logisphere.shipment.service;

import org.saas.logisphere.shipment.dto.GuestTrackingLinkView;
import org.saas.logisphere.shipment.infrastructure.entity.Shipment;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.net.URI;
import java.time.Instant;

@Component
class GuestTrackingLinks {
    private final String base;
    GuestTrackingLinks(@Value("${logisphere.tracking.guest-base-url:http://localhost:5173}") String base) {
        URI uri = URI.create(base);
        if (uri.getHost() == null || uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null
                || !("https".equals(uri.getScheme()) || ("http".equals(uri.getScheme())
                && ("localhost".equals(uri.getHost()) || "127.0.0.1".equals(uri.getHost())))))
            throw new IllegalArgumentException("Invalid guest tracking base URL");
        this.base = base.replaceAll("/+$", "");
    }
    String url(Shipment shipment) { return base + "/marketplace/guest-tracking#token=" + shipment.getGuestTrackingToken(); }
    GuestTrackingLinkView view(Shipment shipment, Instant now) {
        boolean active = shipment.guestTrackingActiveAt(now);
        return new GuestTrackingLinkView(shipment.getGuestTrackingRevokedAt() != null, active,
                shipment.guestTrackingExpiresAt(), active ? url(shipment) : null);
    }
}
