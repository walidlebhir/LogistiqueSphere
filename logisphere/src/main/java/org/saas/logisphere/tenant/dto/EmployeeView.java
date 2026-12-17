package org.saas.logisphere.tenant.dto;

import org.saas.logisphere.tenant.dto.EmployeeRole;

import java.time.Instant;
import java.util.UUID;

public record EmployeeView(UUID id, UUID userId, String email, String firstName, String lastName, EmployeeRole role,
                    UUID agencyId, String status, Instant invitedAt, Instant joinedAt) {
}
