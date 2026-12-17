package org.saas.logisphere.driver.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Chauffeur tel que renvoyé à l'application Business et à l'app chauffeur.
 *
 * @param employeeStatus     INVITED, ACTIVE ou DISABLED (fiche employé du module tenant)
 * @param licenseValid       permis renseigné et non expiré aujourd'hui
 * @param currentVehicleId   véhicule habituel / en cours
 * @param currentVehiclePlate immatriculation de ce véhicule (si connu)
 */
public record DriverView(UUID id, UUID employeeId, UUID userId, String firstName, String lastName, String email,
                         String employeeStatus, UUID agencyId, String licenseNumber, List<String> licenseCategories,
                         LocalDate licenseExpiry, boolean licenseValid, UUID currentVehicleId,
                         String currentVehiclePlate, DriverAvailability availability, List<String> skills,
                         Long version) {
}
