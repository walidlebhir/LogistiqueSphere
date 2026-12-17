package org.saas.logisphere.dispatch.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Création d'une mission (US-DSP-02).
 *
 * @param agencyId       agence de rattachement ; imposée à celle du dispatcher s'il est rattaché à une agence
 * @param windowStart    début du créneau prévu (UTC), facultatif ; sert au contrôle de chevauchement
 * @param windowEnd      fin du créneau prévu (UTC), facultatif
 * @param transportLegId segment de transport (module shipment), facultatif tant que les expéditions ne sont pas branchées
 */
public record CreateMissionRequest(
        @NotNull MissionType type,
        @NotNull @Schema(example = "2026-12-16") LocalDate scheduledDate,
        @Size(max = 200) @Schema(example = "Tournée Casablanca Nord") String label,
        UUID agencyId,
        Instant windowStart,
        Instant windowEnd,
        @Min(0) Integer routeOrder,
        UUID transportLegId) {
}
