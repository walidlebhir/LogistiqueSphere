package org.saas.logisphere.tenant.infrastructure.repository;

import org.saas.logisphere.tenant.dto.EmployeeRole;
import org.saas.logisphere.tenant.infrastructure.entity.Employee;
import org.saas.logisphere.tenant.infrastructure.entity.EmployeeStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmployeeRepository extends JpaRepository<Employee, UUID> {

    Optional<Employee> findByTenantIdAndUserId(UUID tenantId, UUID userId);

    /** Toujours filtré par tenant : un employé d'un autre tenant est introuvable. */
    Optional<Employee> findByIdAndTenantId(UUID id, UUID tenantId);

    List<Employee> findAllByUserId(UUID userId);

    List<Employee> findAllByUserIdAndStatus(UUID userId, EmployeeStatus status);

    List<Employee> findAllByTenantIdOrderByInvitedAtAsc(UUID tenantId);

    List<Employee> findAllByTenantIdAndIdIn(UUID tenantId, java.util.Collection<UUID> ids);

    long countByTenantIdAndRoleAndStatus(UUID tenantId, EmployeeRole role, EmployeeStatus status);
}
