package org.saas.logisphere.support.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Ticket de support vu par son auteur. {@code odooTicketId} vaut {@code null} tant qu'Odoo n'a pas confirmé
 * la création ({@code synced = false}).
 */
public record SupportTicketView(UUID id, String odooTicketId, boolean synced, String category, String subject,
                                String status, UUID tenantId, UUID bookingId, UUID shipmentId, UUID parcelId,
                                Instant createdAt, Instant lastSyncedAt) {
}
