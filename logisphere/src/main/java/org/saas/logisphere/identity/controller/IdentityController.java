package org.saas.logisphere.identity.controller;

import org.saas.logisphere.identity.dto.ActivateRequest;
import org.saas.logisphere.identity.dto.ChangePasswordRequest;
import org.saas.logisphere.identity.dto.LoginRequest;
import org.saas.logisphere.identity.dto.RefreshRequest;
import org.saas.logisphere.identity.dto.UpdateProfileRequest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.saas.logisphere.identity.dto.UserView;
import org.saas.logisphere.identity.service.IdentityService;
import org.saas.logisphere.identity.dto.AuthTokens;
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

/**
 * Authentification et compte courant, sous {@code /api/v1/auth}.
 * login / refresh / logout / activate sont publics ; les autres routes exigent un JWT valide.
 * L'inscription se fait par les modules métier (clients : /api/v1/customers/register/**,
 * transporteurs : /api/v1/carriers/register) qui appellent {@code IdentityService.registerUser}.
 */


@RestController
@RequestMapping("/api/v1/auth")
class IdentityController {

    private final IdentityService identity;

    IdentityController(IdentityService identity) {
        this.identity = identity;
    }

    @PostMapping("/login")
    AuthTokens login(@Valid @RequestBody LoginRequest request) {
        return identity.login(request.email(), request.password());
    }

    @PostMapping("/refresh")
    AuthTokens refresh(@Valid @RequestBody RefreshRequest request) {
        return identity.refresh(request.refreshToken());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@Valid @RequestBody RefreshRequest request) {
        identity.logout(request.refreshToken());
    }

    @PostMapping("/activate")
    AuthTokens activate(@Valid @RequestBody ActivateRequest request) {
        return identity.activate(request.token(), request.password(), request.firstName(), request.lastName());
    }

    @GetMapping("/me")
    UserView me(@AuthenticationPrincipal Jwt jwt) {
        return identity.me(CurrentUser.id(jwt));
    }

    @PutMapping("/me")
    UserView updateProfile(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UpdateProfileRequest request) {
        return identity.updateProfile(CurrentUser.id(jwt), request.firstName(), request.lastName(),
                request.phone(), request.locale());
    }

    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changePassword(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChangePasswordRequest request) {
        identity.changePassword(CurrentUser.id(jwt), request.currentPassword(), request.newPassword());
    }
}
