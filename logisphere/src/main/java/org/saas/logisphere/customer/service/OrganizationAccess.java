package org.saas.logisphere.customer.service;

import org.saas.logisphere.customer.infrastructure.entity.Customer;
import org.saas.logisphere.customer.infrastructure.entity.CustomerType;
import org.saas.logisphere.customer.infrastructure.entity.MembershipStatus;
import org.saas.logisphere.customer.infrastructure.repository.CustomerRepository;
import org.saas.logisphere.shared.domain.ForbiddenOperationException;
import org.saas.logisphere.shared.domain.NotFoundException;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Contrôle d'accès de l'espace client professionnel, toujours côté serveur (RG-TR-13) :
 * l'organisation de l'appelant est relue en base à chaque requête à partir de son identifiant utilisateur
 * (jamais transmise par le client), ce qui rend immédiats un retrait de membre ou un changement de rôle.
 * <ul>
 *   <li>pas de profil client → 404 ;</li>
 *   <li>client particulier → 403 {@code BUSINESS_ACCOUNT_REQUIRED} ;</li>
 *   <li>membre retiré → 403 {@code MEMBERSHIP_REVOKED} ;</li>
 *   <li>action réservée à l'OWNER demandée par un MEMBER → 403 {@code OWNER_REQUIRED}.</li>
 * </ul>
 */
@Component
class OrganizationAccess {

    private final CustomerRepository customers;

    OrganizationAccess(CustomerRepository customers) {
        this.customers = customers;
    }

    Customer requireCustomer(UUID userId) {
        return customers.findByUserId(userId)
                .orElseThrow(() -> new NotFoundException("Aucun profil client pour ce compte"));
    }

    /** OWNER ou MEMBER actif d'une organisation. */
    Customer requireBusinessMember(UUID userId) {
        Customer customer = requireCustomer(userId);
        if (customer.getType() != CustomerType.BUSINESS) {
            throw new ForbiddenOperationException("BUSINESS_ACCOUNT_REQUIRED",
                    "Fonction réservée aux comptes client professionnel");
        }
        if (customer.getMembershipStatus() != MembershipStatus.ACTIVE) {
            throw new ForbiddenOperationException("MEMBERSHIP_REVOKED",
                    "Vous ne faites plus partie de cette organisation");
        }
        return customer;
    }

    /** OWNER actif : collaborateurs, facturation, clés d'API (spec 03 §2). */
    Customer requireOwner(UUID userId) {
        Customer customer = requireBusinessMember(userId);
        if (!customer.isOrganizationOwner()) {
            throw new ForbiddenOperationException("OWNER_REQUIRED",
                    "Réservé au propriétaire du compte entreprise");
        }
        return customer;
    }
}
