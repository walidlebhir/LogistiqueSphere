package org.saas.logisphere.carrier.controller;

import org.saas.logisphere.carrier.service.CarrierService;
import org.saas.logisphere.carrier.dto.CarrierProfile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Modération de la marketplace par Odoo ({@code /internal/carriers}, clé d'API interne). */
@RestController
@RequestMapping("/internal/carriers")
class CarrierInternalController {

    private final CarrierService administration;

    CarrierInternalController(CarrierService administration) {
        this.administration = administration;
    }

    @GetMapping("/pending")
    List<CarrierProfile> pending() {
        return administration.listPendingValidation();
    }

    @PostMapping("/{tenantId}/publish")
    CarrierProfile publish(@PathVariable UUID tenantId) {
        return administration.publish(tenantId);
    }

    @PostMapping("/{tenantId}/reject")
    CarrierProfile reject(@PathVariable UUID tenantId) {
        return administration.rejectPublication(tenantId);
    }

    @PostMapping("/{tenantId}/block")
    CarrierProfile block(@PathVariable UUID tenantId) {
        return administration.block(tenantId);
    }
}
