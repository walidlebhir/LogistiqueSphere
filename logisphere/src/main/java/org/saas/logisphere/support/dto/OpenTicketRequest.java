package org.saas.logisphere.support.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Demande d'ouverture d'un ticket de support (transmise à Odoo Helpdesk par l'outbox).
 * {@code tenantId} : entreprise transporteur concernée ; l'appartenance de l'utilisateur est vérifiée côté serveur.
 */
public record OpenTicketRequest(
        @NotBlank @Pattern(regexp = "LOST|DAMAGED|DELAY|PAYMENT|SUBSCRIPTION|OTHER") String category,
        @NotBlank @Size(max = 200) String subject,
        @NotBlank @Size(max = 4000) String description,
        UUID tenantId, UUID bookingId, UUID shipmentId, UUID parcelId) {
}
