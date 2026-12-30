package org.saas.logisphere.dispatch.dto;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
public record RetryDeliveryRequest(@NotNull LocalDate scheduledDate, Instant windowStart, Instant windowEnd,
        @NotNull @PositiveOrZero Long version, @NotNull UUID driverId, @NotNull UUID vehicleId) {
    @AssertTrue(message="Creneau invalide")
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isWindowValid() {
        return windowStart == null && windowEnd == null || windowStart != null && windowEnd != null && windowEnd.isAfter(windowStart);
    }
}
