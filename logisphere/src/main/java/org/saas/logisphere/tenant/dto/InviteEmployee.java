package org.saas.logisphere.tenant.dto;

import org.saas.logisphere.tenant.dto.EmployeeRole;

import java.util.UUID;

public record InviteEmployee(String email, EmployeeRole role, UUID agencyId, String locale) {
}
