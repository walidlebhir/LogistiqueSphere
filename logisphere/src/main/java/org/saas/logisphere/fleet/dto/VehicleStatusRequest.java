package org.saas.logisphere.fleet.dto;

import jakarta.validation.constraints.Size;

/**
 * Corps des actions de changement de statut (maintenance, hors service, remise en service, archivage).
 *
 * @param reason  motif (journalisé dans l'audit) ; facultatif sauf pour la mise hors service
 * @param version version lue (facultative) : si fournie et périmée → 409
 */
public record VehicleStatusRequest(@Size(max = 200) String reason, Long version) {
}
