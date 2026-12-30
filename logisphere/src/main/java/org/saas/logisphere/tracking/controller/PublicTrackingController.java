package org.saas.logisphere.tracking.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.saas.logisphere.tracking.service.PublicTrackingRateLimiter;
import org.saas.logisphere.tracking.service.PublicTrackingService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.Locale;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/v1/public/tracking")
class PublicTrackingController {
    private static final Pattern NUMBER = Pattern.compile("LS[0-9]{12}");
    private final PublicTrackingService tracking;
    private final PublicTrackingRateLimiter limiter;
    private final org.saas.logisphere.tracking.service.CustomerTrackingService customerTracking;
    PublicTrackingController(PublicTrackingService tracking, PublicTrackingRateLimiter limiter,
            org.saas.logisphere.tracking.service.CustomerTrackingService customerTracking) {
        this.customerTracking = customerTracking;
        this.tracking = tracking;
        this.limiter = limiter;
    }
    @GetMapping
    ResponseEntity<?> lookup(@RequestParam(defaultValue = "") String trackingNumber, HttpServletRequest request) {
        // Use the actual peer (or container's trusted proxy resolution), never arbitrary forwarding headers.
        long retry = limiter.tryAcquire(request.getRemoteAddr());
        if (retry > 0) return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.RETRY_AFTER, Long.toString(retry))
                .body(problem(HttpStatus.TOO_MANY_REQUESTS, "TRACKING_RATE_LIMITED", "Trop de recherches"));
        if (trackingNumber.length() > 64) return invalid();
        String number = trackingNumber.strip().toUpperCase(Locale.ROOT);
        if (!NUMBER.matcher(number).matches()) return invalid();
        var result = tracking.lookup(number);
        if (result.isEmpty()) return ResponseEntity.status(HttpStatus.NOT_FOUND).cacheControl(CacheControl.noStore())
                .body(problem(HttpStatus.NOT_FOUND, "NOT_FOUND", "Expedition introuvable"));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result.get());
    }
    @GetMapping("/guest")
    ResponseEntity<?> guest(@RequestHeader(name = "X-Guest-Tracking-Token", required = false) String token,
            HttpServletRequest request) {
        long retry = limiter.tryAcquire(request.getRemoteAddr());
        if (retry > 0) return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).cacheControl(CacheControl.noStore())
                .header("Referrer-Policy", "no-referrer").header(HttpHeaders.RETRY_AFTER, Long.toString(retry))
                .body(problem(HttpStatus.TOO_MANY_REQUESTS, "TRACKING_RATE_LIMITED", "Trop de recherches"));
        try {
            var result = customerTracking.guestHistory(token);
            if (result.isPresent()) return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate())
                    .header("Referrer-Policy", "no-referrer").body(result.get());
        } catch (org.saas.logisphere.shared.domain.NotFoundException ignored) { /* uniform failure */ }
        return ResponseEntity.status(HttpStatus.NOT_FOUND).cacheControl(CacheControl.noStore().cachePrivate())
                .header("Referrer-Policy", "no-referrer")
                .body(problem(HttpStatus.NOT_FOUND, "GUEST_TRACKING_UNAVAILABLE", "Lien de suivi indisponible"));
    }
    private static ResponseEntity<ProblemDetail> invalid() {
        return ResponseEntity.badRequest().cacheControl(CacheControl.noStore())
                .body(problem(HttpStatus.BAD_REQUEST, "TRACKING_NUMBER_INVALID", "Numero de suivi invalide"));
    }
    private static ProblemDetail problem(HttpStatus status, String code, String detail) {
        var problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("code", code);
        return problem;
    }
}
