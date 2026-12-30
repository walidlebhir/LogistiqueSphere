package org.saas.logisphere.tracking.controller;
import org.saas.logisphere.shared.web.CurrentUser;
import org.saas.logisphere.tracking.dto.CustomerShipmentHistory;
import org.saas.logisphere.tracking.service.CustomerTrackingService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customers/me/bookings")
class CustomerTrackingController {
    private final CustomerTrackingService tracking;
    CustomerTrackingController(CustomerTrackingService tracking) { this.tracking = tracking; }
    @GetMapping("/{bookingId}/guest-tracking")
    ResponseEntity<org.saas.logisphere.shipment.dto.GuestTrackingLinkView> guestLink(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID bookingId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate())
                .header("Referrer-Policy", "no-referrer").body(tracking.guestLink(CurrentUser.id(jwt), bookingId));
    }
    @PostMapping("/{bookingId}/guest-tracking/revoke")
    ResponseEntity<org.saas.logisphere.shipment.dto.GuestTrackingLinkView> revoke(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID bookingId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate())
                .header("Referrer-Policy", "no-referrer").body(tracking.revokeGuestLink(CurrentUser.id(jwt), bookingId));
    }
    @GetMapping("/{bookingId}/history")
    ResponseEntity<CustomerShipmentHistory> history(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID bookingId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate()).body(tracking.history(CurrentUser.id(jwt), bookingId));
    }
}
