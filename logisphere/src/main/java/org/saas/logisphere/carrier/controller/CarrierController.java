package org.saas.logisphere.carrier.controller;

import org.saas.logisphere.carrier.dto.RegisterCarrier;
import org.saas.logisphere.carrier.dto.RegisterRequest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.saas.logisphere.carrier.service.CarrierService;
import org.saas.logisphere.carrier.dto.CarrierRegistration;
import org.springframework.http.HttpStatus;
import org.saas.logisphere.carrier.dto.CarrierProfile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Inscription publique d'une entreprise de transport (application Business), {@code POST /api/v1/carriers/register}.
 * Le tenant créé reste UNDER_REVIEW jusqu'à la validation d'Odoo ; l'administrateur peut déjà se connecter
 * et préparer son profil. La configuration se fait ensuite sous {@code /api/v1/tenants/{tenantId}/carrier}.
 */
@RestController
@RequestMapping("/api/v1/carriers")
class CarrierController {

    private final CarrierService carriers;

    CarrierController(CarrierService carriers) {
        this.carriers = carriers;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    CarrierRegistration register(@Valid @RequestBody RegisterRequest request) {
        return carriers.register(new RegisterCarrier(request.email(), request.password(),
                request.firstName(), request.lastName(), request.phone(), request.locale(),
                request.legalName(), request.displayName()));
    }

    /**
     * Transporteurs publiés (profil public : nom, description, note). Utilisé par l'espace client professionnel
     * pour imposer un transporteur à un lot d'expéditions. Authentification requise (JWT).
     */
    @GetMapping("/published")
    List<CarrierProfile> published() {
        return carriers.listPublished();
    }
}
