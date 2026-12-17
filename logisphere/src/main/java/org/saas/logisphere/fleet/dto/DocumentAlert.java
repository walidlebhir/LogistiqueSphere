package org.saas.logisphere.fleet.dto;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Alerte documentaire (US-FLT-04 / US-FLT-06) : document expirant dans N jours ou déjà expiré.
 *
 * @param subjectType VEHICLE ou DRIVER
 * @param subjectId   identifiant du véhicule ou du chauffeur
 * @param label       immatriculation ou nom du chauffeur
 * @param document    INSURANCE, TECHNICAL_INSPECTION ou DRIVING_LICENSE
 * @param daysLeft    jours restants (négatif si expiré)
 * @param severity    EXPIRED, CRITICAL (≤ 7 jours) ou WARNING (≤ 30 jours)
 */
public record DocumentAlert(String subjectType, UUID subjectId, String label, String document, LocalDate expiresOn,
                            long daysLeft, String severity) {

    /** Sévérité selon les seuils J-30 / J-7 de la spécification. */
    public static String severityOf(long daysLeft) {
        if (daysLeft < 0) {
            return "EXPIRED";
        }
        return daysLeft <= 7 ? "CRITICAL" : "WARNING";
    }
}
