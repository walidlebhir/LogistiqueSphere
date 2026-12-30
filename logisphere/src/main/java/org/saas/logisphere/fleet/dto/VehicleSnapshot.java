package org.saas.logisphere.fleet.dto;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Vue minimale d'un véhicule pour les autres modules (driver, dispatch) : contrôles d'affectation.
 *
 * @param operational vrai si le véhicule peut être affecté à la date demandée (statut + documents, RG-FLT-01)
 */
public record VehicleSnapshot(UUID id, UUID tenantId, String plateNumber, VehicleType type, VehicleStatus status,
                              BigDecimal maxWeightKg, BigDecimal maxVolumeM3, boolean operational, UUID agencyId) {
}
