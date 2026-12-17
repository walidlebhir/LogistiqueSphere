package org.saas.logisphere.driver.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.saas.logisphere.driver.dto.AssignVehicleRequest;
import org.saas.logisphere.driver.dto.CreateDriverRequest;
import org.saas.logisphere.driver.dto.DriverAvailability;
import org.saas.logisphere.driver.dto.DriverView;
import org.saas.logisphere.driver.dto.StartShiftRequest;
import org.saas.logisphere.driver.dto.UpdateDriverRequest;
import org.saas.logisphere.driver.service.DriverService;
import org.saas.logisphere.fleet.dto.DocumentAlert;
import org.saas.logisphere.shared.web.CurrentUser;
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
 * Chauffeurs d'un transporteur, sous {@code /api/v1/tenants/{tenantId}/drivers}.
 * <ul>
 *   <li>Dossiers : lecture ADMIN, FLEET_MANAGER, DISPATCHER ; écriture ADMIN, FLEET_MANAGER.</li>
 *   <li>{@code /me} : le chauffeur connecté (rôle DRIVER) — son dossier, début et fin de service.</li>
 * </ul>
 */
@Tag(name = "Chauffeurs", description = "Dossiers chauffeurs, permis, compétences, service (spéc. 08, 09)")
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/drivers")
class DriverController {

    private final DriverService drivers;

    DriverController(DriverService drivers) {
        this.drivers = drivers;
    }

    @Operation(summary = "Lister les chauffeurs", description = "Filtre facultatif par disponibilité. Triés par nom.")
    @GetMapping
    List<DriverView> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                          @RequestParam(required = false) DriverAvailability availability) {
        return drivers.list(CurrentUser.id(jwt), tenantId, availability);
    }

    @Operation(summary = "Créer un dossier chauffeur",
            description = "Pour un employé du tenant de rôle DRIVER (422 EMPLOYEE_NOT_DRIVER, 409 DRIVER_ALREADY_EXISTS). US-FLT-06.")
    @PostMapping
    ResponseEntity<DriverView> create(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                                      @Valid @RequestBody CreateDriverRequest request) {
        DriverView created = drivers.create(CurrentUser.id(jwt), tenantId, request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.id()).toUri()).body(created);
    }

    @Operation(summary = "Alertes d'expiration des permis", description = "Sous N jours (défaut 30) ou expirés. US-FLT-06.")
    @GetMapping("/license-alerts")
    List<DocumentAlert> licenseAlerts(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                                      @RequestParam(required = false) Integer withinDays) {
        return drivers.licenseAlerts(CurrentUser.id(jwt), tenantId, withinDays);
    }

    @Operation(summary = "Mon dossier chauffeur", description = "Rôle DRIVER.")
    @GetMapping("/me")
    DriverView me(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId) {
        return drivers.me(CurrentUser.id(jwt), tenantId);
    }

    @Operation(summary = "Début de service",
            description = "Permis valide (422 LICENSE_EXPIRED), véhicule compatible (422 LICENSE_CATEGORY_MISMATCH) et affectable. US-DRV-02.")
    @PostMapping("/me/shift/start")
    DriverView startShift(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                          @RequestBody(required = false) StartShiftRequest request) {
        return drivers.startShift(CurrentUser.id(jwt), tenantId, request == null ? null : request.vehicleId());
    }

    @Operation(summary = "Fin de service", description = "Refusée pendant une mission (422 DRIVER_ON_MISSION).")
    @PostMapping("/me/shift/end")
    DriverView endShift(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId) {
        return drivers.endShift(CurrentUser.id(jwt), tenantId);
    }

    @Operation(summary = "Détail d'un chauffeur")
    @GetMapping("/{driverId}")
    DriverView get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID driverId) {
        return drivers.get(CurrentUser.id(jwt), tenantId, driverId);
    }

    @Operation(summary = "Modifier un dossier chauffeur", description = "Permis, catégories, compétences ; `version` obligatoire.")
    @PutMapping("/{driverId}")
    DriverView update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID driverId,
                      @Valid @RequestBody UpdateDriverRequest request) {
        return drivers.update(CurrentUser.id(jwt), tenantId, driverId, request);
    }

    @Operation(summary = "Attribuer le véhicule habituel",
            description = "Catégorie de permis compatible (RG-FLT-02) ; chauffeur hors service. US-FLT-07.")
    @PutMapping("/{driverId}/vehicle")
    DriverView assignVehicle(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                             @PathVariable UUID driverId, @RequestBody(required = false) AssignVehicleRequest request) {
        return drivers.assignVehicle(CurrentUser.id(jwt), tenantId, driverId, request);
    }
}
