package org.saas.logisphere.tenant.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.saas.logisphere.shared.web.CurrentUser;
import org.saas.logisphere.tenant.service.TenantService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;
import java.util.UUID;

public record SettingsRequest(@NotBlank @Pattern(regexp = "[A-Z]{3}") String defaultCurrency,
                       @NotBlank @Size(max = 50) String timezone,
                       @NotBlank @Pattern(regexp = "fr|ar|en") String defaultLocale,
                       boolean autoAcceptBookings) {
}
