package org.saas.logisphere.booking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Refus motivé d'une demande (spec 05 US-COM-08 CA4).
 *
 * @param reason  ZONE_NOT_SERVED, CAPACITY, REFUSED_GOODS ou OTHER
 * @param comment précision libre, obligatoire pour OTHER
 * @param version version lue (verrou optimiste)
 */
public record RejectBookingRequest(@NotBlank String reason, @Size(max = 500) String comment, Long version) {
}
