package org.saas.logisphere.customer.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Corps de {@code POST /api/v1/customers/me/organization/shipment-imports} (US-B2B-04).
 *
 * @param carrierStrategy {@code CHEAPEST} (offre compatible la moins chère par ligne) ou {@code FIXED_CARRIER}
 * @param carrierTenantId transporteur imposé pour tout le lot (obligatoire avec FIXED_CARRIER, interdit sinon)
 */
public record ShipmentImportRequest(@Size(max = 255) String fileName,
                                    @NotBlank @Size(max = CsvUploadRequest.MAX_CHARS) String content,
                                    @NotBlank @Pattern(regexp = "CHEAPEST|FIXED_CARRIER") String carrierStrategy,
                                    UUID carrierTenantId) {
}
