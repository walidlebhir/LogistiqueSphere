package org.saas.logisphere.support.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.saas.logisphere.support.dto.TicketStatusSyncResult;
import org.saas.logisphere.support.dto.TicketStatusUpdateRequest;
import org.saas.logisphere.support.service.SupportService;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Appels Odoo → Spring Boot pour les tickets ({@code /internal/**}, clé {@code X-Internal-Api-Key}).
 * Rejouable : le même statut renvoyé deux fois ne change rien, un statut plus ancien est ignoré.
 */
@Tag(name = "Interne Odoo — support", description = "Synchronisation des statuts de tickets")
@RestController
@RequestMapping("/internal/support-tickets")
class SupportInternalController {

    private final SupportService support;

    SupportInternalController(SupportService support) {
        this.support = support;
    }

    @Operation(summary = "Statut d'un ticket Odoo", description = "404 si le ticket Odoo n'est relié à aucun ticket LogiFlow.")
    @PutMapping("/{odooTicketId}/status")
    TicketStatusSyncResult status(@PathVariable String odooTicketId, @Valid @RequestBody TicketStatusUpdateRequest request) {
        return support.applyOdooStatus(odooTicketId, request);
    }
}
