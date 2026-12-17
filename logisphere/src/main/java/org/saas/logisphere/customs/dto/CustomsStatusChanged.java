package org.saas.logisphere.customs.dto;

import java.time.Instant;
import java.util.UUID;

/** Le statut douanier d'un document a changé. */
public record CustomsStatusChanged(UUID customsDocumentId, UUID shipmentId, String newStatus, Instant occurredAt) {
}
