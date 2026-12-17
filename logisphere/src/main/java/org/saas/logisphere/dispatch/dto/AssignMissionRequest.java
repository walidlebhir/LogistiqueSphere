package org.saas.logisphere.dispatch.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Affectation d'un chauffeur et d'un véhicule (US-DSP-04).
 *
 * @param vehicleId         véhicule ; {@code null} = véhicule habituel du chauffeur
 * @param directAcceptance  vrai si le transporteur n'exige pas l'acceptation du chauffeur (CA3) : l'affectation
 *                          est directement ACCEPTED et la mission ASSIGNED
 * @param version           version lue de la mission (facultative) : périmée → 409
 */
public record AssignMissionRequest(
        @NotNull UUID driverId,
        UUID vehicleId,
        @Schema(defaultValue = "false") boolean directAcceptance,
        Long version) {
}
