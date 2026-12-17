package org.saas.logisphere.pricing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Lieu d'origine ou de destination d'un devis : ville (ou région), code postal facultatif, pays ISO 3166-1. */
public record Place(@NotBlank @Size(max = 100) String city,
                    @Size(max = 100) String region,
                    @Size(max = 20) String postalCode,
                    @NotBlank @Pattern(regexp = "^[A-Z]{2}$") String countryCode) {
}
