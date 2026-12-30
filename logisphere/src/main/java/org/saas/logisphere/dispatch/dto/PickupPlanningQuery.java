package org.saas.logisphere.dispatch.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Size;
import org.saas.logisphere.shipment.dto.PickupPlanningStatus;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.UUID;

/** Filtres facultatifs de la file. Les bornes de date sont des jours locaux inclusifs. */
public record PickupPlanningQuery(
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
        UUID agencyId, Boolean unassigned, @Size(max = 200) String zone,
        @Size(max = 200) String offer, PickupPlanningStatus status) {

    @AssertTrue(message = "Intervalle de dates invalide")
    public boolean isValidDateRange() {
        return (from == null || from.getYear() >= 1 && from.getYear() <= 9999)
                && (to == null || to.getYear() >= 1 && to.getYear() <= 9999)
                && (from == null || to == null || !from.isAfter(to));
    }

    @AssertTrue(message = "Les filtres agence et non affectée sont exclusifs")
    public boolean isValidAgencyFilter() {
        return agencyId == null || !Boolean.TRUE.equals(unassigned);
    }
}
