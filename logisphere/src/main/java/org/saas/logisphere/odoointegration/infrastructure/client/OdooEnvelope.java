package org.saas.logisphere.odoointegration.infrastructure.client;

import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

/**
 * Enveloppe versionnée d'un événement envoyé à Odoo ({@code POST /logiflow/api/v1/events}).
 * {@code eventId} est l'identifiant de la ligne d'outbox : Odoo s'en sert comme clé d'idempotence.
 */
public record OdooEnvelope(UUID eventId, String eventType, int eventVersion, String aggregateType, UUID aggregateId,
                           Instant occurredAt, String correlationId, JsonNode payload) {
}
