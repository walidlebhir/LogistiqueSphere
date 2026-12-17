package org.saas.logisphere.dispatch.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Replanification / ordre dans la tournée (US-DSP-03), libellé. Mission PLANNED ou ASSIGNED uniquement.
 *
 * @param version version lue (verrou optimiste) : périmée → 409 STALE_VERSION
 */
public record RescheduleMissionRequest(
        @NotNull LocalDate scheduledDate,
        @Min(0) Integer routeOrder,
        Instant windowStart,
        Instant windowEnd,
        @Size(max = 200) String label,
        @NotNull Long version) {
}
