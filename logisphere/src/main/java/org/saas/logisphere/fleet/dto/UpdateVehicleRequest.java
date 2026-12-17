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
 * Modification du dossier d'un véhicule (remplacement complet des champs modifiables).
 * L'immatriculation et le type ne changent pas : un autre véhicule = une nouvelle fiche.
 *
 * @param version version lue par le client (verrou optimiste, RG-FLT-04) : si elle a changé entre-temps → 409
 */
public record UpdateVehicleRequest(
        @Size(max = 100) String label,
        @NotNull @Positive @DecimalMax("99999999.99") BigDecimal maxWeightKg,
        @NotNull @Positive @DecimalMax("99999999.99") BigDecimal maxVolumeM3,
        UUID agencyId,
        @Size(max = 20) List<@NotBlank @Size(max = 40) String> equipment,
        LocalDate insuranceExpiry,
        LocalDate inspectionExpiry,
        @NotNull @Schema(description = "Version lue (verrou optimiste)", example = "0") Long version) {
}
