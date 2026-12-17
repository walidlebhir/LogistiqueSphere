package org.saas.logisphere.support.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Un utilisateur a demandé un ticket de support : le module odoointegration l'écrit dans l'outbox (même
 * transaction) pour créer le ticket dans Odoo Helpdesk. Contient uniquement ce dont l'agent support a besoin.
 */
public record SupportTicketRequested(UUID ticketReferenceId, UUID openedByUserId, UUID tenantId, String category,
                                     String subject, String description, UUID bookingId, UUID shipmentId,
                                     UUID parcelId, Instant occurredAt) {
}
