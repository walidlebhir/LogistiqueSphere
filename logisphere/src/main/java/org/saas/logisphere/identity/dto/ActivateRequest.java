package org.saas.logisphere.identity.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.saas.logisphere.identity.service.IdentityService;
import org.saas.logisphere.shared.web.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

public record ActivateRequest(@NotBlank @Size(max = 200) String token, @NotBlank @Size(max = 200) String password,
                       @NotBlank @Size(max = 100) String firstName, @NotBlank @Size(max = 100) String lastName) {
    @Override
    public String toString() {
        return "ActivateRequest[firstName=" + firstName + ", lastName=" + lastName + ", secrets=***]";
    }
}
