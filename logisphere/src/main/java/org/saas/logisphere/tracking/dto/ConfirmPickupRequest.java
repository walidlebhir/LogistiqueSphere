package org.saas.logisphere.tracking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public record ConfirmPickupRequest(@NotBlank @Size(max = 40) String barcode, @NotNull PickupCondition condition,
        UUID recoveryProofId, UUID damagePhotoId, @NotNull Instant occurredAt) {}
