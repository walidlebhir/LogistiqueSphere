package org.saas.logisphere.customer.infrastructure.repository;

import org.saas.logisphere.customer.infrastructure.entity.CustomerOrganization;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface CustomerOrganizationRepository extends JpaRepository<CustomerOrganization, UUID> {
}
