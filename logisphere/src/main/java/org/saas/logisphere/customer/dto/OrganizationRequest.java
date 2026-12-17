package org.saas.logisphere.customer.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Corps de {@code PUT /api/v1/customers/me/organization} (OWNER). {@code businessType} et {@code billingAddress}
 * sont facultatifs : absents, ils restent inchangés. Une nouvelle adresse de facturation crée une nouvelle adresse
 * (les adresses ne sont jamais modifiées car référencées par les réservations et factures).
 */
public record OrganizationRequest(@NotBlank @Size(max = 200) String legalName,
                                  @NotBlank @Size(max = 50) String taxId,
                                  @Email @Size(max = 255) String billingEmail,
                                  @Pattern(regexp = BusinessTypes.PATTERN) String businessType,
                                  @Valid AddressRequest billingAddress) {
}
