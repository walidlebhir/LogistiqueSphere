package org.saas.logisphere.support.dto;

import java.time.Instant;
import java.util.UUID;

/** Un ticket Odoo Helpdesk a été lié à LogiFlow. */
public record SupportTicketCreated(UUID ticketReferenceId, String odooTicketId, Instant occurredAt) {
}
