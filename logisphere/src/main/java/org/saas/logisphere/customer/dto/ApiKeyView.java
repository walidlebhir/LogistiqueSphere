package org.saas.logisphere.customer.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Clé d'API telle qu'affichée à l'OWNER : jamais la valeur, seulement son préfixe (US-B2B-07 CA2). */
public record ApiKeyView(UUID id, String name, String keyPrefix, List<String> scopes, int rateLimitPerMinute,
                         Instant expiresAt, Instant revokedAt, Instant lastUsedAt, long callCount, String status,
                         Instant createdAt) {
}
