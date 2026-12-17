package org.saas.logisphere.customer.dto;

import java.util.UUID;

/**
 * Organisation cliente vue par ses membres : identité légale et fiscale (portée par les factures, US-B2B-01 CA2),
 * type d'activité et adresse de facturation.
 */
public record OrganizationView(UUID id, String legalName, String taxId, String billingEmail, UUID billingAddressId,
                               String businessType, AddressView billingAddress) {
}
