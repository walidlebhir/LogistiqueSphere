package org.saas.logisphere.dispatch.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.AssertTrue;
import java.time.Instant;
import java.time.LocalDate;

public record PlanPickupRequest(@NotNull LocalDate scheduledDate, Instant windowStart, Instant windowEnd,
                                @NotNull @PositiveOrZero Long version) {
    @AssertTrue(message = "Le créneau doit contenir un début et une fin postérieure")
    @com.fasterxml.jackson.annotation.JsonIgnore
    @io.swagger.v3.oas.annotations.media.Schema(hidden = true)
    public boolean isWindowValid() {
        return (windowStart == null && windowEnd == null)
                || (windowStart != null && windowEnd != null && windowEnd.isAfter(windowStart));
    }
}
