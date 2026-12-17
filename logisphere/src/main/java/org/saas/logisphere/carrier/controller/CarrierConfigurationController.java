package org.saas.logisphere.carrier.controller;

import org.saas.logisphere.carrier.dto.AgencyRequest;
import org.saas.logisphere.carrier.dto.HubRequest;
import org.saas.logisphere.carrier.dto.NewAgency;
import org.saas.logisphere.carrier.dto.NewCoverageZone;
import org.saas.logisphere.carrier.dto.NewHub;
import org.saas.logisphere.carrier.dto.ProfileRequest;
import org.saas.logisphere.carrier.dto.UpdateProfile;
import org.saas.logisphere.carrier.dto.ZoneRequest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.saas.logisphere.carrier.service.CarrierService;
import org.saas.logisphere.carrier.dto.CarrierProfile;
import org.saas.logisphere.carrier.dto.OpeningSlot;
import org.saas.logisphere.carrier.dto.SiteView;
import org.saas.logisphere.carrier.dto.ZoneView;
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
 * Configuration de l'entreprise de transport : profil marketplace, agences, hubs et zones de couverture,
 * sous {@code /api/v1/tenants/{tenantId}/carrier}. Lecture : tout employé actif ; écriture : ADMIN
 * (profil : ADMIN ou SALES).
 */
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/carrier")
class CarrierConfigurationController {

    private final CarrierService carriers;

    CarrierConfigurationController(CarrierService carriers) {
        this.carriers = carriers;
    }

    @GetMapping("/profile")
    CarrierProfile profile(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId) {
        return carriers.getProfile(CurrentUser.id(jwt), tenantId);
    }

    @PutMapping("/profile")
    CarrierProfile updateProfile(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                                 @Valid @RequestBody ProfileRequest request) {
        return carriers.updateProfile(CurrentUser.id(jwt), tenantId, new UpdateProfile(
                request.displayName(), request.description(), request.logoUrl(), request.publicEmail(),
                request.publicPhone(), request.openingHours(), request.terms()));
    }

    @PostMapping("/profile/submit")
    CarrierProfile submit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId) {
        return carriers.submitForValidation(CurrentUser.id(jwt), tenantId);
    }

    @PostMapping("/profile/hide")
    CarrierProfile hide(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId) {
        return carriers.hide(CurrentUser.id(jwt), tenantId);
    }

    @GetMapping("/agencies")
    List<SiteView> agencies(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId) {
        return carriers.listAgencies(CurrentUser.id(jwt), tenantId);
    }

    @PostMapping("/agencies")
    @ResponseStatus(HttpStatus.CREATED)
    SiteView openAgency(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                        @Valid @RequestBody AgencyRequest request) {
        return carriers.openAgency(CurrentUser.id(jwt), tenantId, new NewAgency(
                request.name(), request.code(), request.address().toAddress(), request.relayPoint()));
    }

    @PostMapping("/agencies/{agencyId}/close")
    SiteView closeAgency(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID agencyId) {
        return carriers.closeAgency(CurrentUser.id(jwt), tenantId, agencyId);
    }

    @GetMapping("/hubs")
    List<SiteView> hubs(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId) {
        return carriers.listHubs(CurrentUser.id(jwt), tenantId);
    }

    @PostMapping("/hubs")
    @ResponseStatus(HttpStatus.CREATED)
    SiteView openHub(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                     @Valid @RequestBody HubRequest request) {
        return carriers.openHub(CurrentUser.id(jwt), tenantId, new NewHub(
                request.name(), request.code(), request.address().toAddress(), request.capacityM3()));
    }

    @PostMapping("/hubs/{hubId}/close")
    SiteView closeHub(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID hubId) {
        return carriers.closeHub(CurrentUser.id(jwt), tenantId, hubId);
    }

    @GetMapping("/coverage-zones")
    List<ZoneView> zones(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId) {
        return carriers.listCoverageZones(CurrentUser.id(jwt), tenantId);
    }

    @PostMapping("/coverage-zones")
    @ResponseStatus(HttpStatus.CREATED)
    ZoneView defineZone(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                        @Valid @RequestBody ZoneRequest request) {
        return carriers.defineCoverageZone(CurrentUser.id(jwt), tenantId, new NewCoverageZone(
                request.name(), request.countryCode(), request.region(), request.city(), request.postalCodes(),
                request.excluded()));
    }

    @DeleteMapping("/coverage-zones/{zoneId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteZone(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID zoneId) {
        carriers.deleteCoverageZone(CurrentUser.id(jwt), tenantId, zoneId);
    }
}
