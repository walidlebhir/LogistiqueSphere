package org.saas.logisphere.driver.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * Mise à jour du dossier chauffeur (permis, compétences).
 *
 * @param version version lue (verrou optimiste) : périmée → 409 STALE_VERSION
 */
public record UpdateDriverRequest(
        @Size(max = 50) String licenseNumber,
        @Size(max = 5) List<@NotBlank @Size(max = 2) String> licenseCategories,
        LocalDate licenseExpiry,
        @Size(max = 20) List<@NotBlank @Size(max = 40) String> skills,
        @NotNull Long version) {
}
