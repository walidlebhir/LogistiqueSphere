package org.saas.logisphere.fleet.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Enregistrement d'un véhicule (US-FLT-01). Le tenant vient du chemin, jamais du corps.
 *
 * @param plateNumber      immatriculation, unique dans le tenant
 * @param label            marque / modèle (facultatif)
 * @param maxWeightKg      charge utile en kg
 * @param maxVolumeM3      volume utile en m³
 * @param agencyId         agence de rattachement (facultative), doit appartenir au tenant
 * @param equipment        équipements (ex. TAIL_LIFT, REFRIGERATED)
 * @param insuranceExpiry  fin de validité de l'assurance (YYYY-MM-DD)
 * @param inspectionExpiry fin de validité du contrôle technique (YYYY-MM-DD)
 */
public record CreateVehicleRequest(
        @NotBlank @Size(max = 20) @Schema(example = "12345-A-6") String plateNumber,
        @Size(max = 100) @Schema(example = "Renault Master") String label,
        @NotNull VehicleType type,
        @NotNull @Positive @DecimalMax("99999999.99") @Schema(example = "1200") BigDecimal maxWeightKg,
        @NotNull @Positive @DecimalMax("99999999.99") @Schema(example = "12.5") BigDecimal maxVolumeM3,
        UUID agencyId,
        @Size(max = 20) List<@NotBlank @Size(max = 40) String> equipment,
        LocalDate insuranceExpiry,
        LocalDate inspectionExpiry) {
}
