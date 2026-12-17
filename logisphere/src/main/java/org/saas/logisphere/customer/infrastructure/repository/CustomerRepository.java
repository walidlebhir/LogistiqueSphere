package org.saas.logisphere.customer.infrastructure.repository;

import org.saas.logisphere.customer.infrastructure.entity.Customer;
import org.saas.logisphere.customer.infrastructure.entity.MembershipStatus;
import org.saas.logisphere.customer.infrastructure.entity.OrganizationRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {

    Optional<Customer> findByUserId(UUID userId);

    boolean existsByUserId(UUID userId);

    List<Customer> findAllByOrganizationId(UUID organizationId);

    /** Un membre de l'organisation (404 si l'identifiant appartient à une autre organisation). */
    Optional<Customer> findByOrganizationIdAndId(UUID organizationId, UUID id);

    /** Nombre de propriétaires actifs : une organisation doit toujours en garder au moins un (US-B2B-02 CA3). */
    long countByOrganizationIdAndOrgRoleAndMembershipStatus(UUID organizationId, OrganizationRole role,
                                                            MembershipStatus status);
}
