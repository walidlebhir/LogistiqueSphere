package org.saas.logisphere.driver.dto;

import java.util.List;
import java.util.UUID;

/**
 * Vue minimale d'un chauffeur pour le module dispatch (contrôles d'affectation, affichage).
 *
 * @param licenseValidOnDay permis valide à la date de la mission
 * @param canDriveVehicle   catégorie de permis compatible avec le véhicule demandé (RG-FLT-02) ; vrai si aucun véhicule
 */
public record DriverSnapshot(UUID id, UUID tenantId, UUID employeeId, String displayName,
                             DriverAvailability availability, UUID currentVehicleId, List<String> skills,
                             boolean licenseValidOnDay, boolean canDriveVehicle) {
}
