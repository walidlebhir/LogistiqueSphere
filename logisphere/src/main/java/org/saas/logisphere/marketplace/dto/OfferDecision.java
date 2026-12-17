package org.saas.logisphere.marketplace.dto;

import jakarta.validation.constraints.Size;

/** Décision de modération d'une offre par LogiFlow (motif obligatoire pour un refus). */
public record OfferDecision(@Size(max = 500) String reason) {
}
