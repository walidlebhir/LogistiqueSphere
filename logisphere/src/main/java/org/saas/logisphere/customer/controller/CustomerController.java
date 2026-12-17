package org.saas.logisphere.customer.controller;

import org.saas.logisphere.customer.dto.AddressRequest;
import org.saas.logisphere.customer.dto.ChangeMemberRoleRequest;
import org.saas.logisphere.customer.dto.OrganizationView;
import org.saas.logisphere.customer.dto.ConsentRequest;
import org.saas.logisphere.customer.dto.InviteMemberRequest;
import org.saas.logisphere.customer.dto.OrganizationRequest;
import org.saas.logisphere.customer.dto.RegisterBusiness;
import org.saas.logisphere.customer.dto.RegisterBusinessRequest;
import org.saas.logisphere.customer.dto.RegisterIndividual;
import org.saas.logisphere.customer.dto.RegisterIndividualRequest;
import org.saas.logisphere.customer.dto.UpdateOrganization;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.saas.logisphere.customer.service.CustomerService;
import org.saas.logisphere.customer.dto.AccountData;
import org.saas.logisphere.customer.dto.AddressData;
import org.saas.logisphere.customer.dto.AddressView;
import org.saas.logisphere.customer.dto.CustomerProfile;
import org.saas.logisphere.customer.dto.MemberView;
import org.saas.logisphere.shared.web.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Clients marketplace (application Customer), sous {@code /api/v1/customers}.
 * Les deux routes {@code /register/**} sont publiques ; les autres exigent un JWT.
 * {@code /register/business} est l'inscription <b>séparée</b> des clients professionnels (entreprise, e-commerçant,
 * agent import/export, transitaire…), distincte de celle des transporteurs ({@code /api/v1/carriers/register}).
 * Les droits OWNER / MEMBER sont vérifiés dans les services (RG-TR-13).
 * Après inscription, le client se connecte via {@code POST /api/v1/auth/login}.
 */
@RestController
@RequestMapping("/api/v1/customers")
class CustomerController {

    private final CustomerService customers;

    CustomerController(CustomerService customers) {
        this.customers = customers;
    }

    @PostMapping("/register/individual")
    @ResponseStatus(HttpStatus.CREATED)
    CustomerProfile registerIndividual(@Valid @RequestBody RegisterIndividualRequest request) {
        return customers.registerIndividual(new RegisterIndividual(
                request.account().toData(), request.marketingConsent()));
    }

    @PostMapping("/register/business")
    @ResponseStatus(HttpStatus.CREATED)
    CustomerProfile registerBusiness(@Valid @RequestBody RegisterBusinessRequest request) {
        return customers.registerBusiness(new RegisterBusiness(request.owner().toData(),
                request.legalName(), request.taxId(), request.billingEmail(), request.billingAddress().toData(),
                request.marketingConsent(), request.businessType()));
    }

    @PostMapping("/me")
    @ResponseStatus(HttpStatus.CREATED)
    CustomerProfile createProfile(@AuthenticationPrincipal Jwt jwt, @RequestBody(required = false) ConsentRequest request) {
        return customers.createIndividualProfile(CurrentUser.id(jwt), request != null && request.marketingConsent());
    }

    @GetMapping("/me")
    CustomerProfile me(@AuthenticationPrincipal Jwt jwt) {
        return customers.myProfile(CurrentUser.id(jwt));
    }

    @PutMapping("/me/consent")
    CustomerProfile consent(@AuthenticationPrincipal Jwt jwt, @RequestBody ConsentRequest request) {
        return customers.updateMarketingConsent(CurrentUser.id(jwt), request.marketingConsent());
    }

    @PutMapping("/me/organization")
    CustomerProfile updateOrganization(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody OrganizationRequest request) {
        return customers.updateOrganization(CurrentUser.id(jwt), new UpdateOrganization(
                request.legalName(), request.taxId(), request.billingEmail(), request.businessType(),
                request.billingAddress() == null ? null : request.billingAddress().toData()));
    }

    /** Organisation du client connecté (OWNER ou MEMBER actif). */
    @GetMapping("/me/organization")
    OrganizationView organization(@AuthenticationPrincipal Jwt jwt) {
        return customers.myOrganization(CurrentUser.id(jwt));
    }

    @GetMapping("/me/organization/members")
    List<MemberView> members(@AuthenticationPrincipal Jwt jwt) {
        return customers.listMembers(CurrentUser.id(jwt));
    }

    @PostMapping("/me/organization/members")
    @ResponseStatus(HttpStatus.CREATED)
    MemberView inviteMember(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody InviteMemberRequest request) {
        return customers.inviteMember(CurrentUser.id(jwt), request.email(), request.locale());
    }

    /** Change le rôle d'un membre (OWNER) ; 422 LAST_OWNER si l'organisation perdrait son dernier OWNER. */
    @PutMapping("/me/organization/members/{memberId}/role")
    MemberView changeMemberRole(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID memberId,
                                @Valid @RequestBody ChangeMemberRoleRequest request) {
        return customers.changeMemberRole(CurrentUser.id(jwt), memberId, request.role());
    }

    /** Retire un membre (OWNER) : accès coupé, ses réservations restent à l'organisation. */
    @DeleteMapping("/me/organization/members/{memberId}")
    MemberView removeMember(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID memberId) {
        return customers.removeMember(CurrentUser.id(jwt), memberId);
    }

    @GetMapping("/me/addresses")
    List<AddressView> addresses(@AuthenticationPrincipal Jwt jwt) {
        return customers.listAddresses(CurrentUser.id(jwt));
    }

    @PostMapping("/me/addresses")
    @ResponseStatus(HttpStatus.CREATED)
    AddressView addAddress(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AddressRequest request) {
        return customers.addAddress(CurrentUser.id(jwt), request.toData());
    }
}
