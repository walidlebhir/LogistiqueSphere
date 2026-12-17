package org.saas.logisphere.tenant.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.saas.logisphere.tenant.dto.EmployeeRole;

import java.util.UUID;

public record InviteRequest(@NotBlank @Email @Size(max = 255) String email, @NotNull EmployeeRole role,
                     UUID agencyId, @Pattern(regexp = "fr|ar|en") String locale) {
}
