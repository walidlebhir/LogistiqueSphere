package org.saas.logisphere.dispatch.dto;

import org.saas.logisphere.driver.dto.DriverSummary;
import org.saas.logisphere.fleet.dto.DocumentAlert;
import org.saas.logisphere.fleet.dto.FleetSummary;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Tableau de bord des opérations d'une journée (dispatcher, admin, responsable flotte).
 *
 * @param missionsByStatus missions du jour par statut
 * @param missionsToPlan   missions PLANNED sans proposition en cours, jusqu'à ce jour inclus (US-DSP-01)
 * @param openIncidents    incidents OPEN ou ESCALATED
 * @param alerts           alertes documentaires (véhicules + permis), les plus urgentes d'abord (10 au plus)
 */
public record OperationsOverview(LocalDate date, Map<MissionStatus, Long> missionsByStatus, long missionsToPlan,
                                 FleetSummary fleet, DriverSummary drivers, long openIncidents,
                                 List<DocumentAlert> alerts) {
}
