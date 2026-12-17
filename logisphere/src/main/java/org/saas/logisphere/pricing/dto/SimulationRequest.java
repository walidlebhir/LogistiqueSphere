package org.saas.logisphere.pricing.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Simulateur du commercial (US-COM-04 CA4) et estimation publique (US-VIS-01) : colis et trajet. */
public record SimulationRequest(@Valid @NotNull Place origin,
                                @Valid @NotNull Place destination,
                                @NotNull @DecimalMin("0.001") BigDecimal weightKg,
                                @DecimalMin("0.01") BigDecimal lengthCm,
                                @DecimalMin("0.01") BigDecimal widthCm,
                                @DecimalMin("0.01") BigDecimal heightCm,
                                boolean fragile,
                                @DecimalMin("0") BigDecimal declaredValue,
                                boolean insured,
                                LocalDate pickupDate) {

    public ParcelSpec parcel() {
        return new ParcelSpec(weightKg, lengthCm, widthCm, heightCm, fragile, declaredValue, insured, pickupDate);
    }
}
