package org.saas.logisphere.tenant.infrastructure.repository;

import org.saas.logisphere.tenant.infrastructure.entity.Tenant;
import org.saas.logisphere.tenant.infrastructure.entity.TenantStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TenantRepository extends JpaRepository<Tenant, UUID> {

    Optional<Tenant> findByOdooRef(String odooRef);

    /** Provisioning idempotent : une requête Odoo rejouée retrouve le tenant déjà créé. */
    Optional<Tenant> findByProvisioningKey(String provisioningKey);

    List<Tenant> findAllByStatusOrderBySubmittedAtAsc(TenantStatus status);

    List<Tenant> findAllByIdIn(Collection<UUID> ids);
}
