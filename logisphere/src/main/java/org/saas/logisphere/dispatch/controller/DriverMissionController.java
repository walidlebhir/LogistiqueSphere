package org.saas.logisphere.dispatch.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.saas.logisphere.dispatch.dto.MissionView;
import org.saas.logisphere.dispatch.dto.ReasonRequest;
import org.saas.logisphere.dispatch.service.DispatchService;
import org.saas.logisphere.shared.web.CurrentUser;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Missions du chauffeur connecté (rôle DRIVER), sous {@code /api/v1/tenants/{tenantId}/my-missions}.
 * Une mission qui ne lui est pas affectée renvoie 404 (RG-DRV-01).
 */
@Tag(name = "Mes missions (chauffeur)", description = "Acceptation, démarrage, fin et échec des missions (spéc. 08)")
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/my-missions")
class DriverMissionController {

    private final DispatchService dispatch;

    DriverMissionController(DispatchService dispatch) {
        this.dispatch = dispatch;
    }

    @Operation(summary = "Mes missions", description = "Période [from, to] (défaut : aujourd'hui), dans l'ordre de tournée. US-DRV-03.")
    @GetMapping
    List<MissionView> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return dispatch.myMissions(CurrentUser.id(jwt), tenantId, from, to);
    }

    @Operation(summary = "Accepter l'affectation", description = "Mission → ASSIGNED (RG-DSP-01). Idempotent.")
    @PostMapping("/{missionId}/accept")
    MissionView accept(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID missionId) {
        return dispatch.accept(CurrentUser.id(jwt), tenantId, missionId);
    }

    @Operation(summary = "Refuser l'affectation", description = "Motif obligatoire ; mission → PLANNED, dispatcher alerté. US-DSP-05.")
    @PostMapping("/{missionId}/decline")
    MissionView decline(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID missionId,
                        @Valid @RequestBody ReasonRequest request) {
        return dispatch.decline(CurrentUser.id(jwt), tenantId, missionId, request.reason());
    }

    @Operation(summary = "Démarrer la mission", description = "Le chauffeur doit être en service (422 DRIVER_OFF_DUTY).")
    @PostMapping("/{missionId}/start")
    MissionView start(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID missionId) {
        return dispatch.start(CurrentUser.id(jwt), tenantId, missionId);
    }

    @GetMapping("/{missionId}/pickup-contact")
    org.springframework.http.ResponseEntity<org.saas.logisphere.shipment.dto.PickupContact> pickupContact(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID missionId) {
        return org.springframework.http.ResponseEntity.ok()
                .cacheControl(org.springframework.http.CacheControl.noStore())
                .body(dispatch.pickupContact(CurrentUser.id(jwt), tenantId, missionId));
    }

    @Operation(summary = "Terminer la mission", description = "IN_PROGRESS → COMPLETED.")
    @PostMapping("/{missionId}/complete")
    MissionView complete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID missionId) {
        return dispatch.complete(CurrentUser.id(jwt), tenantId, missionId);
    }

}
