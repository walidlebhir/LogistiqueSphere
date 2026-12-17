package org.saas.logisphere.shipment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.saas.logisphere.shared.web.CurrentUser;
import org.saas.logisphere.shared.web.PageResponse;
import org.saas.logisphere.shipment.dto.IncidentStatus;
import org.saas.logisphere.shipment.dto.IncidentType;
import org.saas.logisphere.shipment.dto.IncidentView;
import org.saas.logisphere.shipment.dto.ReportIncidentRequest;
import org.saas.logisphere.shipment.dto.ResolveIncidentRequest;
import org.saas.logisphere.shipment.service.IncidentService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.UUID;

/** Incidents d'un transporteur, sous {@code /api/v1/tenants/{tenantId}/incidents}. Droits : voir {@link IncidentService}. */
@Tag(name = "Incidents", description = "Déclaration, escalade et résolution des incidents (spéc. 06, 07, 08)")
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/incidents")
class IncidentController {

    private final IncidentService incidents;

    IncidentController(IncidentService incidents) {
        this.incidents = incidents;
    }

    @Operation(summary = "Lister les incidents", description = "Les plus récents d'abord. Un chauffeur ne voit que ses déclarations.")
    @GetMapping
    PageResponse<IncidentView> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                                    @RequestParam(required = false) IncidentStatus status,
                                    @RequestParam(required = false) IncidentType type,
                                    @RequestParam(required = false) UUID vehicleId,
                                    @RequestParam(required = false) UUID missionId,
                                    @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "20") int size) {
        return incidents.list(CurrentUser.id(jwt), tenantId, status, type, vehicleId, missionId, page, size);
    }

    @Operation(summary = "Déclarer un incident",
            description = "BREAKDOWN/ACCIDENT : vehicleId obligatoire, le véhicule passe hors service. Rôles : ADMIN, DISPATCHER, AGENT, FLEET_MANAGER, DRIVER.")
    @PostMapping
    ResponseEntity<IncidentView> report(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                                        @Valid @RequestBody ReportIncidentRequest request) {
        IncidentView created = incidents.report(CurrentUser.id(jwt), tenantId, request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.id()).toUri()).body(created);
    }

    @Operation(summary = "Détail d'un incident")
    @GetMapping("/{incidentId}")
    IncidentView get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID incidentId) {
        return incidents.get(CurrentUser.id(jwt), tenantId, incidentId);
    }

    @Operation(summary = "Escalader à l'administrateur", description = "OPEN → ESCALATED. Rôles : ADMIN, DISPATCHER.")
    @PostMapping("/{incidentId}/escalate")
    IncidentView escalate(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID incidentId) {
        return incidents.escalate(CurrentUser.id(jwt), tenantId, incidentId);
    }

    @Operation(summary = "Résoudre un incident",
            description = "→ RESOLVED avec commentaire. Rôles : ADMIN, DISPATCHER ; FLEET_MANAGER pour panne/accident.")
    @PostMapping("/{incidentId}/resolve")
    IncidentView resolve(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID incidentId,
                         @Valid @RequestBody ResolveIncidentRequest request) {
        return incidents.resolve(CurrentUser.id(jwt), tenantId, incidentId, request.note());
    }
}
