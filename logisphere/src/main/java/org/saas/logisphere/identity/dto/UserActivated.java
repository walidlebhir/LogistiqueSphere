package org.saas.logisphere.identity.dto;

import java.time.Instant;
import java.util.UUID;

/** Un compte invité a été activé : l'utilisateur a choisi son mot de passe. */
public record UserActivated(UUID userId, String email, Instant occurredAt) {
}
