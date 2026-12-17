package org.saas.logisphere.support.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.Instant;

/**
 * Statut d'un ticket envoyé par Odoo. {@code updatedAt} : date de la modification dans Odoo ; une mise à jour
 * plus ancienne que la dernière appliquée est ignorée (messages reçus dans le désordre).
 */
public record TicketStatusUpdateRequest(
        @NotBlank @Pattern(regexp = "OPEN|IN_PROGRESS|WAITING_CUSTOMER|ESCALATED|RESOLVED|CLOSED") String status,
        @NotNull Instant updatedAt) {
}
