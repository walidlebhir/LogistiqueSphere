package org.saas.logisphere.driver.dto;

import java.util.UUID;

/**
 * Début de service (US-DRV-02) : véhicule confirmé par le chauffeur (scan de la plaque ou sélection).
 * {@code null} = véhicule habituel.
 */
public record StartShiftRequest(UUID vehicleId) {
}
