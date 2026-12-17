package org.saas.logisphere.support.dto;

/** Résultat d'une synchronisation de statut : {@code APPLIED} ou {@code STALE_IGNORED} (mise à jour plus ancienne). */
public record TicketStatusSyncResult(String odooTicketId, String outcome, String status) {
}
