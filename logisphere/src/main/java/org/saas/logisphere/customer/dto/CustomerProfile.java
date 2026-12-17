package org.saas.logisphere.customer.dto;

import java.util.UUID;

/**
 * Profil du client connecté. Pour un client professionnel : rôle dans l'organisation (OWNER / MEMBER),
 * statut d'appartenance (ACTIVE / REMOVED) et organisation.
 */
public record CustomerProfile(UUID customerId, UUID userId, String email, String firstName, String lastName,
                              String type, String organizationRole, boolean marketingConsent,
                              OrganizationView organization, String membershipStatus) {
}
