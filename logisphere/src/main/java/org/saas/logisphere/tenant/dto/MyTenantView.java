package org.saas.logisphere.tenant.dto;

import org.saas.logisphere.tenant.dto.EmployeeRole;

import java.util.UUID;

public record MyTenantView(UUID tenantId, String name, String tenantStatus, EmployeeRole role, String membershipStatus, UUID agencyId) {
}
