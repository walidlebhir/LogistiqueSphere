package org.saas.logisphere.dispatch.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Mission telle que renvoyée au dispatcher et au chauffeur.
 *
 * @param assignment  affectation active (PROPOSED ou ACCEPTED), {@code null} si aucune
 * @param history     toutes les affectations, de la plus ancienne à la plus récente (renseigné dans le détail)
 * @param parcelCount nombre de colis rattachés
 * @param version     à renvoyer pour replanifier (verrou optimiste)
 */
public record MissionView(UUID id, MissionType type, MissionStatus status, String label, UUID agencyId,
                          LocalDate scheduledDate, Instant windowStart, Instant windowEnd, Integer routeOrder,
                          UUID transportLegId, String failureReason, String cancelReason, int parcelCount,
                          AssignmentView assignment, List<AssignmentView> history, Instant createdAt,
                          Instant updatedAt, Long version, int scannedParcelCount, Instant deliveryDepartedAt, UUID retryOfMissionId) {
}
