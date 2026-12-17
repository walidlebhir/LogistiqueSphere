package org.saas.logisphere.odoointegration.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.saas.logisphere.odoointegration.dto.OutboxEventView;
import org.saas.logisphere.odoointegration.dto.OutboxStats;
import org.saas.logisphere.odoointegration.dto.RelayReport;
import org.saas.logisphere.odoointegration.service.OdooIntegrationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Supervision de l'outbox Spring Boot → Odoo, sous {@code /internal/odoo} (clé {@code X-Internal-Api-Key}) :
 * consulter la file, relancer un événement DEAD après correction, forcer un passage du relais.
 */
@Tag(name = "Interne Odoo — outbox", description = "Supervision et relance des envois vers Odoo")
@RestController
@RequestMapping("/internal/odoo")
class OdooIntegrationController {

    private final OdooIntegrationService integration;

    OdooIntegrationController(OdooIntegrationService integration) {
        this.integration = integration;
    }

    @Operation(summary = "Événements de l'outbox", description = "Filtre optionnel status = PENDING, FAILED, DEAD ou SENT ; 200 au plus.")
    @GetMapping("/outbox")
    List<OutboxEventView> list(@RequestParam(required = false) String status,
                               @RequestParam(defaultValue = "50") int limit) {
        return integration.listOutbox(status, limit);
    }

    @Operation(summary = "Compteurs par statut", description = "Un nombre de DEAD supérieur à zéro demande une intervention.")
    @GetMapping("/outbox/stats")
    OutboxStats stats() {
        return integration.stats();
    }

    @Operation(summary = "Relancer un événement", description = "Remet un événement DEAD ou FAILED en file. 409 s'il est déjà envoyé.")
    @PostMapping("/outbox/{eventId}/retry")
    OutboxEventView retry(@PathVariable UUID eventId) {
        return integration.retry(eventId);
    }

    @Operation(summary = "Forcer un passage du relais", description = "Envoie immédiatement les événements dus.")
    @PostMapping("/outbox/relay")
    RelayReport relay() {
        return integration.relayDue();
    }
}
