package org.saas.logisphere.dispatch.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Motif obligatoire : annulation de mission, refus d'affectation. */
public record ReasonRequest(@NotBlank @Size(max = 200) String reason) {
}
