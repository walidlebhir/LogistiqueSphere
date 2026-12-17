package org.saas.logisphere.booking.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.saas.logisphere.booking.dto.BookShipmentRequests;
import org.saas.logisphere.booking.dto.BookingView;
import org.saas.logisphere.booking.service.BookingService;
import org.saas.logisphere.pricing.dto.OfferEstimate;
import org.saas.logisphere.shared.web.CurrentUser;
import org.saas.logisphere.shared.web.PageResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Réservations du client professionnel (spec 03 US-B2B-04 CA3/CA4), sous {@code /api/v1/customers/me/organization}.
 * L'organisation est toujours déduite de l'utilisateur (relue en base) ; une ressource d'une autre organisation → 404.
 */
@Tag(name = "Réservations (client professionnel)", description = "Comparer les offres et réserver des demandes prêtes")
@RestController
@RequestMapping("/api/v1/customers/me/organization")
class BookingController {

    private final BookingService bookings;

    BookingController(BookingService bookings) {
        this.bookings = bookings;
    }

    @Operation(summary = "Comparer les offres pour une demande READY",
            description = "Prix TTC calculé sur les grilles en vigueur (non enregistré), de la moins chère à la plus chère ; "
                    + "offres indisponibles avec motif (OUT_OF_ZONE, NO_RATE, LIMITS_EXCEEDED, COD_NOT_ALLOWED…).")
    @GetMapping("/shipment-requests/{requestId}/offers")
    List<OfferEstimate> offers(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID requestId) {
        return bookings.compareOffers(CurrentUser.id(jwt), requestId);
    }

    @Operation(summary = "Réserver des demandes chez l'offre choisie",
            description = "Une réservation par demande (1 à 100). Devis figé ; quota SHIPMENTS (403) ; "
                    + "acceptation automatique → CONFIRMED avec numéro de suivi, sinon PENDING_ACCEPTANCE avec échéance. "
                    + "409 REQUEST_NOT_READY si une demande est déjà réservée.")
    @PostMapping("/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    List<BookingView> book(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody BookShipmentRequests request) {
        return bookings.bookShipmentRequests(CurrentUser.id(jwt), request);
    }

    @GetMapping("/bookings")
    PageResponse<BookingView> list(@AuthenticationPrincipal Jwt jwt,
                                   @RequestParam(required = false) String status,
                                   @RequestParam(defaultValue = "0") int page,
                                   @RequestParam(defaultValue = "20") int size) {
        return bookings.listForOrganization(CurrentUser.id(jwt), status, page, size);
    }

    @GetMapping("/bookings/{bookingId}")
    BookingView get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID bookingId) {
        return bookings.getForOrganization(CurrentUser.id(jwt), bookingId);
    }

    @Operation(summary = "Annuler une réservation non confirmée", description = "US-CLI-14 ; la demande redevient READY.")
    @PostMapping("/bookings/{bookingId}/cancel")
    BookingView cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID bookingId,
                       @RequestParam(required = false) Long version) {
        return bookings.cancelForOrganization(CurrentUser.id(jwt), bookingId, version);
    }
}
