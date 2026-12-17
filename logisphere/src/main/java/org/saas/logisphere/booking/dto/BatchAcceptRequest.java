package org.saas.logisphere.booking.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** Acceptation en lot (spec 05 US-COM-08 CA5). */
public record BatchAcceptRequest(@NotEmpty @Size(max = 50) List<@NotNull UUID> bookingIds) {
}
