package org.saas.logisphere.customer.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Corps de {@code POST /api/v1/integration/shipment-requests} (API publique B2B, US-B2B-08), mêmes champs que
 * le modèle CSV. Les montants sont des décimaux (jamais de flottant binaire), dans la devise {@code currency}.
 */
public record ApiShipmentRequest(@NotBlank @Size(max = 100) String orderReference,
                                 @NotBlank @Size(max = 150) String recipientName,
                                 @NotBlank @Pattern(regexp = "[+0-9 ().\\-]{6,30}") String recipientPhone,
                                 @NotBlank @Size(max = 255) String addressLine1,
                                 @NotBlank @Size(max = 100) String city,
                                 @Size(max = 20) String postalCode,
                                 @NotBlank @Pattern(regexp = "[A-Z]{2}") String countryCode,
                                 @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 7, fraction = 3)
                                 BigDecimal weightKg,
                                 @DecimalMin(value = "0", inclusive = false) @Digits(integer = 6, fraction = 2)
                                 BigDecimal lengthCm,
                                 @DecimalMin(value = "0", inclusive = false) @Digits(integer = 6, fraction = 2)
                                 BigDecimal widthCm,
                                 @DecimalMin(value = "0", inclusive = false) @Digits(integer = 6, fraction = 2)
                                 BigDecimal heightCm,
                                 @NotBlank @Size(max = 255) String contents,
                                 @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal declaredValue,
                                 @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal codAmount,
                                 @Pattern(regexp = "[A-Z]{3}") String currency,
                                 UUID carrierTenantId) {
}
