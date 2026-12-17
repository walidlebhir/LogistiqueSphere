package org.saas.logisphere.customer.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Corps de {@code POST /api/v1/customers/register/business} (inscription publique d'un client professionnel). */
public record RegisterBusinessRequest(@NotNull @Valid AccountRequest owner,
                                      @NotBlank @Size(max = 200) String legalName,
                                      @NotBlank @Size(max = 50) String taxId,
                                      @Email @Size(max = 255) String billingEmail,
                                      @NotNull @Valid AddressRequest billingAddress,
                                      boolean marketingConsent,
                                      @Pattern(regexp = BusinessTypes.PATTERN) String businessType) {
}
