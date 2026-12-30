package org.saas.logisphere.booking.controller;

import org.saas.logisphere.booking.dto.TrackingBookingItem;
import org.saas.logisphere.booking.service.BookingService;
import org.saas.logisphere.shared.web.CurrentUser;
import org.saas.logisphere.shared.web.PageResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/customers/me/bookings")
class CustomerTrackingBookingsController {
    private final BookingService bookings;
    CustomerTrackingBookingsController(BookingService bookings) { this.bookings = bookings; }
    @GetMapping
    ResponseEntity<PageResponse<TrackingBookingItem>> list(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate())
                .body(bookings.trackingBookings(CurrentUser.id(jwt), page, size));
    }
}
