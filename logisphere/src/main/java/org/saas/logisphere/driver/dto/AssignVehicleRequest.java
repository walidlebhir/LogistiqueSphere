package org.saas.logisphere.driver.dto;

import java.util.UUID;

/** Véhicule habituel d'un chauffeur (US-FLT-07) ; {@code null} pour le retirer. */
public record AssignVehicleRequest(UUID vehicleId) {
}
