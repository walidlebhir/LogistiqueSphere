package org.saas.logisphere.customer.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Saisie d'un destinataire réutilisable du carnet B2B (US-B2B-03) : nom et téléphone obligatoires. */
public record RecipientRequest(@Size(max = 100) String label,
                               @NotBlank @Size(max = 150) String contactName,
                               @NotBlank @Size(max = 30) @Pattern(regexp = "[+0-9 ().\\-]{6,30}") String contactPhone,
                               @NotBlank @Size(max = 255) String line1,
                               @Size(max = 255) String line2,
                               @NotBlank @Size(max = 100) String city,
                               @Size(max = 100) String region,
                               @Size(max = 20) String postalCode,
                               @NotBlank @Pattern(regexp = "[A-Z]{2}") String countryCode) {

    public AddressData toData() {
        return new AddressData(label, contactName, contactPhone, line1, line2, city, region, postalCode, countryCode,
                null, null);
    }
}
