package org.saas.logisphere.dispatch.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.saas.logisphere.dispatch.dto.AssignMissionRequest;
import org.saas.logisphere.dispatch.dto.CreateMissionRequest;
import org.saas.logisphere.dispatch.dto.MissionStatus;
import org.saas.logisphere.dispatch.dto.MissionType;
import org.saas.logisphere.dispatch.dto.MissionView;
import org.saas.logisphere.dispatch.dto.OperationsOverview;
import org.saas.logisphere.dispatch.dto.ReasonRequest;
import org.saas.logisphere.dispatch.dto.RescheduleMissionRequest;
import org.saas.logisphere.dispatch.service.DispatchService;
import org.saas.logisphere.shared.web.CurrentUser;
import org.saas.logisphere.shared.web.PageResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Planification des missions par le dispatcher, sous {@code /api/v1/tenants/{tenantId}}.
 * Écriture : ADMIN, DISPATCHER ; lecture : + FLEET_MANAGER. Périmètre d'agence du dispatcher (RG-DSP-06).
 */
@Tag(name = "Dispatch", description = "Missions, tournées, affectations et tableau de bord des opérations (spéc. 06)")
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}")
class DispatchController {

    private final DispatchService dispatch;

    DispatchController(DispatchService dispatch) {
        this.dispatch = dispatch;
    }

    @GetMapping("/delivery-failures")
    PageResponse<org.saas.logisphere.dispatch.dto.DeliveryFailureView> deliveryFailures(@AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID tenantId, @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) {
        return dispatch.deliveryFailures(CurrentUser.id(jwt), tenantId, page, size);
    }

    @Operation(summary = "Tableau de bord des opérations",
            description = "Missions du jour par statut, missions à planifier, flotte, chauffeurs, incidents ouverts, alertes documentaires.")
    @GetMapping("/operations/overview")
    OperationsOverview overview(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return dispatch.overview(CurrentUser.id(jwt), tenantId, date);
    }

    @Operation(summary = "Lister les missions",
            description = "Période [from, to] (défaut : aujourd'hui), filtres statut, type, agence. Triées par date et ordre de tournée.")
    @GetMapping("/missions")
    PageResponse<MissionView> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                   @RequestParam(required = false) MissionStatus status,
                                   @RequestParam(required = false) MissionType type,
                                   @RequestParam(required = false) UUID agencyId,
                                   @RequestParam(defaultValue = "0") int page,
                                   @RequestParam(defaultValue = "50") int size) {
        return dispatch.list(CurrentUser.id(jwt), tenantId, from, to, status, type, agencyId, page, size);
    }

    @Operation(summary = "Créer une mission", description = "PICKUP, TRANSFER, DELIVERY ou RETURN, statut PLANNED. US-DSP-02.")
    @PostMapping("/missions")
    ResponseEntity<MissionView> create(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                                       @Valid @RequestBody CreateMissionRequest request) {
        MissionView created = dispatch.create(CurrentUser.id(jwt), tenantId, request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.id()).toUri()).body(created);
    }

    @Operation(summary = "Détail d'une mission", description = "Avec l'historique des affectations.")
    @GetMapping("/missions/{missionId}")
    MissionView get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID missionId) {
        return dispatch.get(CurrentUser.id(jwt), tenantId, missionId);
    }

    @Operation(summary = "Replanifier une mission",
            description = "Date, ordre de tournée, créneau, libellé ; `version` obligatoire. 409 ASSIGNMENT_CONFLICT si chevauchement.")
    @PutMapping("/missions/{missionId}/schedule")
    MissionView reschedule(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID missionId,
                           @Valid @RequestBody RescheduleMissionRequest request) {
        return dispatch.reschedule(CurrentUser.id(jwt), tenantId, missionId, request);
    }

    @Operation(summary = "Affecter chauffeur et véhicule",
            description = """
                    US-DSP-04. Contrôles bloquants : permis valide (422 LICENSE_EXPIRED), catégorie compatible
                    (422 LICENSE_CATEGORY_MISMATCH), véhicule affectable (422 VEHICLE_NOT_ASSIGNABLE),
                    pas de chevauchement (409 ASSIGNMENT_CONFLICT). Réaffectation : l'ancienne affectation est révoquée.""")
    @PostMapping("/missions/{missionId}/assign")
    MissionView assign(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID missionId,
                       @Valid @RequestBody AssignMissionRequest request) {
        return dispatch.assign(CurrentUser.id(jwt), tenantId, missionId, request);
    }

    @PostMapping("/missions/{missionId}/plan-delivery")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    MissionView planDelivery(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID missionId,
            @Valid @RequestBody org.saas.logisphere.dispatch.dto.PlanPickupRequest request) {
        return dispatch.planDirectDelivery(CurrentUser.id(jwt), tenantId, missionId, request);
    }

    @PostMapping("/missions/{missionId}/retry-delivery")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    MissionView retryDelivery(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID missionId,
            @Valid @RequestBody org.saas.logisphere.dispatch.dto.RetryDeliveryRequest request) {
        return dispatch.retryDelivery(CurrentUser.id(jwt), tenantId, missionId, request);
    }

    @Operation(summary = "Annuler une mission", description = "Motif obligatoire ; impossible une fois démarrée (409). US-DSP-10.")
    @PostMapping("/missions/{missionId}/cancel")
    MissionView cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID missionId,
                       @Valid @RequestBody ReasonRequest request) {
        return dispatch.cancel(CurrentUser.id(jwt), tenantId, missionId, request.reason());
    }
}
