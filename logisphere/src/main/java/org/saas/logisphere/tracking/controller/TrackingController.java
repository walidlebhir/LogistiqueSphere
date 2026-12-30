package org.saas.logisphere.tracking.controller;

import jakarta.validation.Valid;
import org.saas.logisphere.shared.web.CurrentUser;
import org.saas.logisphere.tracking.dto.PickupScanRequest;
import org.saas.logisphere.tracking.dto.PickupScanView;
import org.saas.logisphere.tracking.service.TrackingService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/my-missions/{missionId}")
class TrackingController {
    private final TrackingService tracking;

    TrackingController(TrackingService tracking) {
        this.tracking = tracking;
    }

    @PostMapping("/fail")
    org.saas.logisphere.dispatch.dto.MissionView fail(@AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID tenantId, @PathVariable UUID missionId,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody org.saas.logisphere.dispatch.dto.FailMissionRequest request) {
        return tracking.failMission(CurrentUser.id(jwt), tenantId, missionId, key, request.reason());
    }

    @PostMapping("/scan-load")
    org.saas.logisphere.tracking.dto.DeliveryLoadView scanLoad(@AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID tenantId, @PathVariable UUID missionId, @RequestHeader("Idempotency-Key") String key,
            @Valid @RequestBody org.saas.logisphere.tracking.dto.DeliveryLoadRequest request) {
        return tracking.scanLoad(CurrentUser.id(jwt), tenantId, missionId, key, request);
    }

    @PostMapping("/depart-delivery")
    org.saas.logisphere.tracking.dto.DeliveryLoadView departDelivery(@AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID tenantId, @PathVariable UUID missionId, @RequestHeader("Idempotency-Key") String key,
            @Valid @RequestBody org.saas.logisphere.tracking.dto.DeliveryDepartureRequest request) {
        return tracking.departDelivery(CurrentUser.id(jwt), tenantId, missionId, key, request);
    }

    @PostMapping("/fail-delivery")
    org.saas.logisphere.tracking.dto.DeliveryLoadView failDelivery(@AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID tenantId, @PathVariable UUID missionId, @RequestHeader("Idempotency-Key") String key,
            @Valid @RequestBody org.saas.logisphere.tracking.dto.FailDeliveryRequest request) {
        return tracking.failDelivery(CurrentUser.id(jwt), tenantId, missionId, key, request);
    }

    @PostMapping("/confirm-delivery")
    org.saas.logisphere.tracking.dto.DeliveryLoadView confirmDelivery(@AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID tenantId, @PathVariable UUID missionId, @RequestHeader("Idempotency-Key") String key,
            @Valid @RequestBody org.saas.logisphere.tracking.dto.ConfirmDeliveryRequest request) {
        return tracking.confirmDelivery(CurrentUser.id(jwt), tenantId, missionId, key, request);
    }

    @PostMapping("/confirm-pickup")
    org.saas.logisphere.tracking.dto.PickupConfirmationView confirmPickup(@AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID tenantId, @PathVariable UUID missionId, @RequestHeader("Idempotency-Key") String key,
            @Valid @RequestBody org.saas.logisphere.tracking.dto.ConfirmPickupRequest request) {
        return tracking.confirmPickup(CurrentUser.id(jwt), tenantId, missionId, key, request);
    }

    @PostMapping("/pickup-scan")
    PickupScanView pickupScan(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
            @PathVariable UUID missionId, @Valid @RequestBody PickupScanRequest request) {
        return tracking.verifyPickup(CurrentUser.id(jwt), tenantId, missionId, request);
    }
}
