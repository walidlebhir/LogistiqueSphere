package org.saas.logisphere.tenant.controller;

import org.saas.logisphere.tenant.dto.InviteEmployee;
import org.saas.logisphere.tenant.dto.InviteRequest;
import org.saas.logisphere.tenant.dto.ResubmitRequest;
import org.saas.logisphere.tenant.dto.RoleRequest;
import org.saas.logisphere.tenant.dto.SettingsRequest;
import org.saas.logisphere.tenant.dto.UpdateSettings;

import jakarta.validation.Valid;
import org.saas.logisphere.shared.web.CurrentUser;
import org.saas.logisphere.tenant.service.TenantService;
import org.saas.logisphere.tenant.dto.EmployeeView;
import org.saas.logisphere.tenant.dto.MyTenantView;
import org.saas.logisphere.tenant.dto.TenantView;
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

/**
 * Configuration de l'entreprise transporteur et gestion des employés (application Business), sous
 * {@code /api/v1/tenants}. Le tenantId du chemin est toujours vérifié contre l'appartenance de l'utilisateur.
 */
@RestController
@RequestMapping("/api/v1/tenants")
class TenantController {

    private final TenantService tenants;

    TenantController(TenantService tenants) {
        this.tenants = tenants;
    }

    @GetMapping("/mine")
    List<MyTenantView> mine(@AuthenticationPrincipal Jwt jwt) {

        return tenants.listMyTenants(CurrentUser.id(jwt));
    }

    @GetMapping("/{tenantId}")
    TenantView get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId) {
        return tenants.getTenant(CurrentUser.id(jwt), tenantId);
    }

    @PutMapping("/{tenantId}/settings")
    TenantView updateSettings(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                              @Valid @RequestBody SettingsRequest request) {
        return tenants.updateSettings(CurrentUser.id(jwt), tenantId, new UpdateSettings(
                request.defaultCurrency(), request.timezone(), request.defaultLocale(), request.autoAcceptBookings()));
    }

    @PostMapping("/{tenantId}/resubmit")
    TenantView resubmit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                        @Valid @RequestBody(required = false) ResubmitRequest request) {
        return tenants.resubmit(CurrentUser.id(jwt), tenantId, request == null ? null : request.name());
    }

    @PostMapping("/{tenantId}/invitation/accept")
    EmployeeView acceptInvitation(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId) {
        return tenants.acceptInvitation(CurrentUser.id(jwt), tenantId);
    }

    @GetMapping("/{tenantId}/employees")
    List<EmployeeView> employees(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId) {
        return tenants.listEmployees(CurrentUser.id(jwt), tenantId);
    }

    @PostMapping("/{tenantId}/employees")
    @ResponseStatus(HttpStatus.CREATED)
    EmployeeView invite(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                        @Valid @RequestBody InviteRequest request) {
        return tenants.inviteEmployee(CurrentUser.id(jwt), tenantId, new InviteEmployee(
                request.email(), request.role(), request.agencyId(), request.locale()));
    }

    @PutMapping("/{tenantId}/employees/{employeeId}/role")
    EmployeeView changeRole(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                            @PathVariable UUID employeeId, @Valid @RequestBody RoleRequest request) {
        return tenants.changeEmployeeRole(CurrentUser.id(jwt), tenantId, employeeId, request.role(), request.agencyId());
    }

    @PostMapping("/{tenantId}/employees/{employeeId}/disable")
    EmployeeView disable(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID employeeId) {
        return tenants.disableEmployee(CurrentUser.id(jwt), tenantId, employeeId);
    }

    @PostMapping("/{tenantId}/employees/{employeeId}/reactivate")
    EmployeeView reactivate(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID employeeId) {
        return tenants.reactivateEmployee(CurrentUser.id(jwt), tenantId, employeeId);
    }
}
