package org.saas.logisphere.dispatch.dto;

import jakarta.validation.constraints.NotNull;

/** Échec d'une mission par le chauffeur, avec motif normalisé (US-DRV-09 CA1). */
public record FailMissionRequest(@NotNull FailureReason reason) {

    /** Motifs normalisés d'échec. */
    public enum FailureReason { ABSENT, WRONG_ADDRESS, REFUSED, ACCESS_DENIED, COD_UNAVAILABLE, DAMAGED, MISSING_PARCEL, OTHER }
}
