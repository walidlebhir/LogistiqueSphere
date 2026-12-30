package org.saas.logisphere.dispatch.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/** Agence choisie manuellement et version lue dans la file. */
public record AssignPickupAgencyRequest(@NotNull UUID agencyId, @NotNull @Min(0) Long version) {}
