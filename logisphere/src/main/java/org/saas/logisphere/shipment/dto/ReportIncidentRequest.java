package org.saas.logisphere.shipment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * Déclaration d'un incident (US-DRV-11, US-AGT-11, US-DSP-09).
 *
 * @param vehicleId    véhicule concerné (obligatoire pour BREAKDOWN / ACCIDENT : il passera hors service)
 * @param missionId    mission concernée (facultative)
 * @param shipmentId   expédition concernée (facultative), doit appartenir au transporteur
 * @param evidenceUrls liens vers les photos déjà déposées dans le stockage privé
 */
public record ReportIncidentRequest(
        @NotNull IncidentType type,
        @NotBlank @Size(max = 2000) @Schema(example = "Crevaison sur l'A7, dépanneuse appelée") String description,
        UUID vehicleId,
        UUID missionId,
        UUID shipmentId,
        @Size(max = 10) List<@NotBlank @Size(max = 500) @Pattern(regexp = "^https://.+",
                message = "doit être une URL https") String> evidenceUrls) {
}
