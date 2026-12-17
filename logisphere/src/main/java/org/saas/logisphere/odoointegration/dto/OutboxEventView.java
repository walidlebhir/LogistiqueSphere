package org.saas.logisphere.odoointegration.dto;

import java.time.Instant;
import java.util.UUID;

/** Vue d'un événement de l'outbox (supervision, relance manuelle). Sans le contenu (payload). */
public record OutboxEventView(UUID id, String eventType, int eventVersion, String aggregateType, UUID aggregateId,
                              String status, int attempts, Instant nextAttemptAt, String lastError,
                              Instant createdAt, Instant sentAt, String correlationId) {
}
