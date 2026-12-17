package org.saas.logisphere.tenant.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.saas.logisphere.tenant.service.TenantService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;
import java.util.UUID;

public record ProvisionRequest(@NotBlank @Size(max = 100) String provisioningKey,
                        @NotBlank @Size(max = 50) String odooRef,
                        @NotBlank @Size(max = 200) String name,
                        @NotBlank @Email @Size(max = 255) String adminEmail,
                        @Pattern(regexp = "fr|ar|en") String adminLocale) {
}
