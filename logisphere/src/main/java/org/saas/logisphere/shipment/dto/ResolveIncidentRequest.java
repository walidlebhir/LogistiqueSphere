package org.saas.logisphere.shipment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Résolution d'un incident : commentaire obligatoire (US-DSP-09 CA1). */
public record ResolveIncidentRequest(@NotBlank @Size(max = 2000) String note) {
}
