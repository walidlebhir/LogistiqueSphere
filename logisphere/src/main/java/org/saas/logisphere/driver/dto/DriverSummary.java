package org.saas.logisphere.driver.dto;

import java.util.Map;

/**
 * Synthèse des chauffeurs pour les tableaux de bord.
 *
 * @param byAvailability   nombre de chauffeurs par disponibilité
 * @param expiringLicenses permis expirant sous 30 jours ou expirés
 */
public record DriverSummary(Map<DriverAvailability, Long> byAvailability, long total, long expiringLicenses) {
}
