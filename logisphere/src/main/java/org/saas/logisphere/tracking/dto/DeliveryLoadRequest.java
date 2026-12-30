package org.saas.logisphere.tracking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public record DeliveryLoadRequest(@NotBlank @Size(max = 40) String barcode, @NotNull Instant occurredAt) {}
