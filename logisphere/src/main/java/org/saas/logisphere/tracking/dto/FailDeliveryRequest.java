package org.saas.logisphere.tracking.dto;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
public record FailDeliveryRequest(@NotNull Reason reason, @Size(max=500) String comment, UUID photoId, @NotNull Instant occurredAt) {
    public enum Reason { ABSENT, WRONG_ADDRESS, REFUSED, ACCESS_DENIED, DAMAGED, OTHER }
}
