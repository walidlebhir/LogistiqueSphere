package org.saas.logisphere.support.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.saas.logisphere.shared.web.CurrentUser;
import org.saas.logisphere.support.dto.OpenTicketRequest;
import org.saas.logisphere.support.dto.SupportTicketView;
import org.saas.logisphere.support.service.SupportService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Tickets de support de l'utilisateur connecté, sous {@code /api/v1/support-tickets}. La création est
 * asynchrone vers Odoo Helpdesk : le ticket est d'abord renvoyé avec {@code synced = false}.
 */
@Tag(name = "Support", description = "Tickets Odoo Helpdesk (spéc. 15 §3)")
@RestController
@RequestMapping("/api/v1/support-tickets")
class SupportController {

    private final SupportService support;

    SupportController(SupportService support) {
        this.support = support;
    }

    @Operation(summary = "Ouvrir un ticket", description = "Transmis à Odoo par l'outbox ; numéro Odoo disponible ensuite.")
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    SupportTicketView open(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody OpenTicketRequest request) {
        return support.openTicket(CurrentUser.id(jwt), request);
    }

    @Operation(summary = "Mes tickets")
    @GetMapping
    List<SupportTicketView> mine(@AuthenticationPrincipal Jwt jwt) {
        return support.listMyTickets(CurrentUser.id(jwt));
    }

    @Operation(summary = "Détail d'un de mes tickets", description = "404 si le ticket appartient à un autre utilisateur.")
    @GetMapping("/{ticketId}")
    SupportTicketView one(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID ticketId) {
        return support.getMyTicket(CurrentUser.id(jwt), ticketId);
    }
}
