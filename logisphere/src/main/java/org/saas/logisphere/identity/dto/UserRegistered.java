package org.saas.logisphere.identity.dto;

import java.time.Instant;
import java.util.UUID;

/** Un compte a été créé par inscription (mot de passe défini). */
public record UserRegistered(UUID userId, String email, Instant occurredAt) {
}
