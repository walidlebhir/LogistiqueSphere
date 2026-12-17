package org.saas.logisphere.pricing.controller;

import io.swagger.v3.oas.annotations.Operation;
import org.saas.logisphere.pricing.dto.OfferEstimate;
import org.saas.logisphere.pricing.dto.Place;
import org.saas.logisphere.pricing.dto.SimulationRequest;
import org.saas.logisphere.pricing.service.PricingService;
import org.saas.logisphere.shared.domain.DomainException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Estimation publique du prix des offres d'un transporteur (spec 01 US-VIS-01 CA2/CA3), sans compte, sous
 * {@code /api/v1/public/marketplace}. Prix TTC « estimation, prix garanti à la réservation » ; rien n'est enregistré.
 */
@RestController
@RequestMapping("/api/v1/public/marketplace")
class PricingPublicController {

    private static final BigDecimal MAX_WEIGHT = new BigDecimal("30000");

    private final PricingService pricing;

    PricingPublicController(PricingService pricing) {
        this.pricing = pricing;
    }

    @Operation(summary = "Estimer le prix des offres d'un transporteur",
            description = "Offres chiffrées de la moins chère à la plus chère, puis offres indisponibles avec leur motif.")
    @GetMapping("/carriers/{carrierId}/estimate")
    List<OfferEstimate> estimate(@PathVariable UUID carrierId,
                                 @RequestParam String originCity,
                                 @RequestParam String destinationCity,
                                 @RequestParam(defaultValue = "MA") String originCountry,
                                 @RequestParam(defaultValue = "MA") String destinationCountry,
                                 @RequestParam BigDecimal weightKg,
                                 @RequestParam(required = false) BigDecimal lengthCm,
                                 @RequestParam(required = false) BigDecimal widthCm,
                                 @RequestParam(required = false) BigDecimal heightCm) {
        if (weightKg.signum() <= 0 || weightKg.compareTo(MAX_WEIGHT) > 0) {
            throw new DomainException("INVALID_WEIGHT", "Poids invalide");
        }
        return pricing.estimateForCarrier(carrierId, new SimulationRequest(place(originCity, originCountry),
                place(destinationCity, destinationCountry), weightKg, positive(lengthCm), positive(widthCm),
                positive(heightCm), false, null, false, null));
    }

    private static Place place(String city, String country) {
        if (city == null || city.isBlank() || city.length() > 100 || country == null || !country.matches("^[A-Z]{2}$")) {
            throw new DomainException("INVALID_PLACE", "Ville ou pays invalide");
        }
        return new Place(city.strip(), null, null, country);
    }

    private static BigDecimal positive(BigDecimal value) {
        return value == null || value.signum() <= 0 ? null : value;
    }
}
