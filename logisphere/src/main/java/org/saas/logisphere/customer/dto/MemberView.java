package org.saas.logisphere.customer.dto;

import java.time.Instant;
import java.util.UUID;

/** Membre d'une organisation B2B : rôle, statut d'appartenance (ACTIVE / REMOVED) et statut du compte global. */
public record MemberView(UUID customerId, UUID userId, String email, String firstName, String lastName,
                         String organizationRole, String accountStatus, String membershipStatus, Instant removedAt) {
}
