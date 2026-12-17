package org.saas.logisphere.fleet.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.saas.logisphere.fleet.dto.CreateVehicleRequest;
import org.saas.logisphere.fleet.dto.DocumentAlert;
import org.saas.logisphere.fleet.dto.UpdateVehicleRequest;
import org.saas.logisphere.fleet.dto.VehicleStatus;
import org.saas.logisphere.fleet.dto.VehicleStatusRequest;
import org.saas.logisphere.fleet.dto.VehicleType;
import org.saas.logisphere.fleet.dto.VehicleView;
import org.saas.logisphere.fleet.service.FleetService;
import org.saas.logisphere.shared.web.CurrentUser;
import org.saas.logisphere.shared.web.PageResponse;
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

import java.util.List;
import java.util.UUID;

/**
 * Flotte d'un transporteur, sous {@code /api/v1/tenants/{tenantId}/vehicles}.
 * <p>
 * Le contrôleur valide les entrées, lit l'utilisateur dans le JWT et délègue à {@link FleetService},
 * qui vérifie l'appartenance au tenant et le rôle (lecture : ADMIN, FLEET_MANAGER, DISPATCHER ;
 * écriture : ADMIN, FLEET_MANAGER). Un véhicule d'un autre tenant renvoie 404.
 */
@Tag(name = "Flotte", description = "Véhicules, documents et disponibilité (spéc. 09)")
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/vehicles")
class FleetController {

    private final FleetService fleet;

    FleetController(FleetService fleet) {
        this.fleet = fleet;
    }

    @Operation(summary = "Lister les véhicules",
            description = "Filtres facultatifs ; véhicules archivés exclus par défaut. Rôles : ADMIN, FLEET_MANAGER, DISPATCHER.")
    @GetMapping
    PageResponse<VehicleView> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                                   @RequestParam(required = false) VehicleStatus status,
                                   @RequestParam(required = false) VehicleType type,
                                   @RequestParam(required = false) UUID agencyId,
                                   @Parameter(description = "Recherche sur l'immatriculation ou le libellé")
                                   @RequestParam(required = false) String search,
                                   @RequestParam(defaultValue = "false") boolean includeArchived,
                                   @RequestParam(defaultValue = "0") int page,
                                   @RequestParam(defaultValue = "20") int size) {
        return fleet.list(CurrentUser.id(jwt), tenantId, status, type, agencyId, search, includeArchived, page, size);
    }

    @Operation(summary = "Enregistrer un véhicule",
            description = "US-FLT-01. Immatriculation unique (409 PLATE_ALREADY_EXISTS), quota VEHICLES (403 QUOTA_EXCEEDED). Rôles : ADMIN, FLEET_MANAGER.")
    @PostMapping
    ResponseEntity<VehicleView> register(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                                         @Valid @RequestBody CreateVehicleRequest request) {
        VehicleView created = fleet.register(CurrentUser.id(jwt), tenantId, request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.id()).toUri()).body(created);
    }

    @Operation(summary = "Alertes documentaires des véhicules",
            description = "Assurance / contrôle technique expirant sous N jours (défaut 30) ou expirés. US-FLT-04.")
    @GetMapping("/document-alerts")
    List<DocumentAlert> documentAlerts(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                                       @RequestParam(required = false) Integer withinDays) {
        return fleet.documentAlerts(CurrentUser.id(jwt), tenantId, withinDays);
    }

    @Operation(summary = "Détail d'un véhicule")
    @GetMapping("/{vehicleId}")
    VehicleView get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID vehicleId) {
        return fleet.get(CurrentUser.id(jwt), tenantId, vehicleId);
    }

    @Operation(summary = "Modifier un véhicule",
            description = "Capacité, agence, équipements, dates des documents. `version` obligatoire (409 STALE_VERSION si périmée).")
    @PutMapping("/{vehicleId}")
    VehicleView update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID vehicleId,
                       @Valid @RequestBody UpdateVehicleRequest request) {
        return fleet.update(CurrentUser.id(jwt), tenantId, vehicleId, request);
    }

    @Operation(summary = "Envoyer en maintenance", description = "AVAILABLE/IN_USE → MAINTENANCE (409 sinon). US-FLT-02.")
    @PostMapping("/{vehicleId}/maintenance")
    VehicleView maintenance(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID vehicleId,
                            @Valid @RequestBody(required = false) VehicleStatusRequest request) {
        return fleet.sendToMaintenance(CurrentUser.id(jwt), tenantId, vehicleId, request);
    }

    @Operation(summary = "Mettre hors service", description = "Motif obligatoire (panne, accident…).")
    @PostMapping("/{vehicleId}/out-of-service")
    VehicleView outOfService(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                             @PathVariable UUID vehicleId, @Valid @RequestBody VehicleStatusRequest request) {
        return fleet.putOutOfService(CurrentUser.id(jwt), tenantId, vehicleId, request);
    }

    @Operation(summary = "Remettre en service",
            description = "→ AVAILABLE. Refusé si un document est expiré (422 VEHICLE_DOCUMENT_EXPIRED).")
    @PostMapping("/{vehicleId}/return-to-service")
    VehicleView returnToService(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                                @PathVariable UUID vehicleId,
                                @Valid @RequestBody(required = false) VehicleStatusRequest request) {
        return fleet.returnToService(CurrentUser.id(jwt), tenantId, vehicleId, request);
    }

    @Operation(summary = "Archiver un véhicule",
            description = "RG-FLT-03 : jamais supprimé, passe OUT_OF_SERVICE et archivé ; libère le quota VEHICLES.")
    @PostMapping("/{vehicleId}/archive")
    VehicleView archive(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID vehicleId,
                        @Valid @RequestBody(required = false) VehicleStatusRequest request) {
        return fleet.archive(CurrentUser.id(jwt), tenantId, vehicleId, request);
    }
}
