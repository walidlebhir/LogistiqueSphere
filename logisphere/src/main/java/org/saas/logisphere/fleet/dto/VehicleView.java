package org.saas.logisphere.fleet.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Véhicule tel que renvoyé à l'application Business.
 *
 * @param documentsValid vrai si assurance et contrôle technique sont valides aujourd'hui
 * @param assignable     vrai si le véhicule peut recevoir une affectation aujourd'hui (RG-FLT-01)
 * @param version        à renvoyer dans les modifications (verrou optimiste)
 */
public record VehicleView(UUID id, String plateNumber, String label, VehicleType type, BigDecimal maxWeightKg,
                          BigDecimal maxVolumeM3, UUID agencyId, List<String> equipment, LocalDate insuranceExpiry,
                          LocalDate inspectionExpiry, VehicleStatus status, boolean documentsValid,
                          boolean assignable, Instant archivedAt, Instant createdAt, Instant updatedAt, Long version) {
}
