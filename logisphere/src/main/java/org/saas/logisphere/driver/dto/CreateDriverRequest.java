package org.saas.logisphere.driver.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Création du dossier chauffeur (US-FLT-06) pour un employé existant du tenant, de rôle DRIVER.
 * L'employé est d'abord invité par l'administrateur (module tenant), puis son dossier est complété ici.
 *
 * @param licenseCategories catégories détenues parmi A, B, C, CE, D (RG-FLT-02)
 * @param skills            compétences, ex. FRAGILE, ADR, REFRIGERATED, INTERNATIONAL
 */
public record CreateDriverRequest(
        @NotNull UUID employeeId,
        @Size(max = 50) @Schema(example = "B-123456") String licenseNumber,
        @Size(max = 5) @Schema(example = "[\"B\",\"C\"]") List<@NotBlank @Size(max = 2) String> licenseCategories,
        LocalDate licenseExpiry,
        @Size(max = 20) List<@NotBlank @Size(max = 40) String> skills) {
}
