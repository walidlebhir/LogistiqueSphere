package org.saas.logisphere.dispatch.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.saas.logisphere.dispatch.service.PickupPlanningService;
import org.saas.logisphere.shared.web.CurrentUser;
import org.saas.logisphere.shared.web.PageResponse;
import org.saas.logisphere.shipment.dto.PickupPlanningView;
import org.saas.logisphere.dispatch.dto.PickupPlanningQuery;
import org.saas.logisphere.dispatch.dto.AssignPickupAgencyRequest;
import org.saas.logisphere.shipment.dto.PickupAgencyAssignmentView;
import org.springdoc.core.annotations.ParameterObject;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Dispatch")
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/pickup-planning")
class PickupPlanningController {
    private final PickupPlanningService planning;

    PickupPlanningController(PickupPlanningService planning) {
        this.planning = planning;
    }

    @Operation(summary = "Lister les collectes à planifier",
            description = "US-DSP-01, RG-DSP-06, RG-TR-12. ADMIN ou DISPATCHER. Expéditions admissibles sans mission PICKUP active; périmètre tenant et agence.")
    @ApiResponse(responseCode = "200", description = "Page des collectes à planifier")
    @ApiResponse(responseCode = "400", description = "Filtres invalides (VALIDATION_ERROR) ou paramètre de mauvais type (MALFORMED_REQUEST)",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "Authentification requise", content = @Content)
    @ApiResponse(responseCode = "403", description = "Rôle non autorisé (FORBIDDEN)",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Transporteur ou agence inconnu ou hors périmètre (NOT_FOUND)",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping(produces = "application/json")
    PageResponse<PickupPlanningView> pickupPlanning(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                                                    @Parameter(description = "Index de page, ramené à 0 si négatif")
                                                    @RequestParam(defaultValue = "0") int page,
                                                    @Parameter(description = "Taille de page, bornée entre 1 et 100")
                                                    @RequestParam(defaultValue = "20") int size,
                                                    @Valid @ModelAttribute @ParameterObject PickupPlanningQuery filters) {
        return planning.list(CurrentUser.id(jwt), tenantId, filters, page, size);
    }

    @Operation(operationId = "assignPickupAgency", summary = "Rattacher manuellement une agence à une expédition",
            description = "US-DSP-01, RG-DSP-06, RG-TR-12/42/60. ADMIN ou DISPATCHER global, agence active du tenant ; rattachement initial uniquement.")
    @ApiResponse(responseCode = "200", description = "Agence rattachée")
    @ApiResponse(responseCode = "400", description = "VALIDATION_ERROR ou MALFORMED_REQUEST",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "Authentification requise", content = @Content)
    @ApiResponse(responseCode = "403", description = "Rôle non autorisé", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Expédition/agence active introuvable ou hors périmètre",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Version périmée ou expédition indisponible pour le rattachement",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping(value = "/{shipmentId}/assign-agency", produces = "application/json")
    PickupAgencyAssignmentView assignAgency(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                                            @PathVariable UUID shipmentId, @Valid @RequestBody AssignPickupAgencyRequest request) {
        return planning.assignAgency(CurrentUser.id(jwt), tenantId, shipmentId, request);
    }

    @Operation(operationId = "planLinkedPickup", summary = "Planifier la collecte d'un colis",
            description = "ADMIN ou DISPATCHER dans son périmètre ; agence active, une seule mission PICKUP active par colis.")
    @ApiResponse(responseCode = "201", description = "Mission de collecte planifiée")
    @ApiResponse(responseCode = "400", description = "VALIDATION_ERROR ou MALFORMED_REQUEST",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "Authentification requise", content = @Content)
    @ApiResponse(responseCode = "403", description = "Rôle non autorisé",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Expédition ou agence active introuvable dans ce périmètre",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "STALE_VERSION, PICKUP_NOT_PLANNABLE ou PICKUP_ALREADY_PLANNED",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping(value = "/{shipmentId}/plan", produces = "application/json")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    org.saas.logisphere.dispatch.dto.MissionView plan(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
            @PathVariable UUID shipmentId, @Valid @RequestBody org.saas.logisphere.dispatch.dto.PlanPickupRequest request) {
        return planning.plan(CurrentUser.id(jwt), tenantId, shipmentId, request);
    }
}
