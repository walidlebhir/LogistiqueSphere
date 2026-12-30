package org.saas.logisphere.tracking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PickupScanRequest(@NotBlank @Size(max = 40) String barcode, @NotNull PickupCondition condition) {}
