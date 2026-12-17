package org.saas.logisphere.tenant.dto;

import jakarta.validation.constraints.NotNull;
import org.saas.logisphere.tenant.dto.EmployeeRole;

import java.util.UUID;

public record RoleRequest(@NotNull EmployeeRole role, UUID agencyId) {
}
