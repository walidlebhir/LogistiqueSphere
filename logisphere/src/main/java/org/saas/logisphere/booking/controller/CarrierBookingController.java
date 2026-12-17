package org.saas.logisphere.booking.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.saas.logisphere.booking.dto.BatchAcceptRequest;
import org.saas.logisphere.booking.dto.CarrierBookingView;
import org.saas.logisphere.booking.dto.RejectBookingRequest;
import org.saas.logisphere.booking.service.BookingService;
import org.saas.logisphere.shared.web.CurrentUser;
import org.saas.logisphere.shared.web.PageResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * File des demandes du transporteur (spec 05 US-COM-08), sous {@code /api/v1/tenants/{tenantId}/bookings}.
 * Rôles : ADMIN, SALES ; réservation d'un autre tenant → 404.
 */
@Tag(name = "Demandes de réservation", description = "Accepter ou refuser les demandes (spéc. 05)")
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/bookings")
class CarrierBookingController {

    private final BookingService bookings;

    CarrierBookingController(BookingService bookings) {
        this.bookings = bookings;
    }

    @Operation(summary = "Lister les demandes", description = "status=PENDING_ACCEPTANCE : tri par échéance SLA (CA1).")
    @GetMapping
    PageResponse<CarrierBookingView> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                                          @RequestParam(required = false) String status,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size) {
        return bookings.listForCarrier(CurrentUser.id(jwt), tenantId, status, page, size);
    }

    @GetMapping("/{bookingId}")
    CarrierBookingView get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                           @PathVariable UUID bookingId) {
        return bookings.getForCarrier(CurrentUser.id(jwt), tenantId, bookingId);
    }

    @Operation(summary = "Accepter", description = "CA3 : CONFIRMED, numéro de suivi, expédition créée. 409 si déjà traitée.")
    @PostMapping("/{bookingId}/accept")
    CarrierBookingView accept(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                              @PathVariable UUID bookingId, @RequestParam(required = false) Long version) {
        return bookings.accept(CurrentUser.id(jwt), tenantId, bookingId, version);
    }

    @Operation(summary = "Accepter en lot", description = "CA5 : 1 à 50 demandes, tout ou rien.")
    @PostMapping("/accept")
    List<CarrierBookingView> acceptAll(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                                       @Valid @RequestBody BatchAcceptRequest request) {
        return bookings.acceptAll(CurrentUser.id(jwt), tenantId, request.bookingIds());
    }

    @Operation(summary = "Refuser", description = "CA4 : motif ZONE_NOT_SERVED, CAPACITY, REFUSED_GOODS ou OTHER (+ texte).")
    @PostMapping("/{bookingId}/reject")
    CarrierBookingView reject(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                              @PathVariable UUID bookingId, @Valid @RequestBody RejectBookingRequest request) {
        return bookings.reject(CurrentUser.id(jwt), tenantId, bookingId, request);
    }
}
