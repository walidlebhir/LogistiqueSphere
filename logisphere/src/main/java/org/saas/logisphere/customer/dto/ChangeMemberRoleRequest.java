package org.saas.logisphere.customer.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Corps de {@code PUT /api/v1/customers/me/organization/members/{memberId}/role}. */
public record ChangeMemberRoleRequest(@NotBlank @Pattern(regexp = "OWNER|MEMBER") String role) {
}
