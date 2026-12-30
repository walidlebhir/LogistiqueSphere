package org.saas.logisphere.tracking.dto;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
public record ConfirmDeliveryRequest(@NotBlank @Size(max=40) String barcode, @NotBlank @Size(max=150) String recipientName,
        @NotNull UUID signatureId, @NotNull Instant occurredAt,
        @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
        @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
        @Size(max=500) String locationJustification) {}
