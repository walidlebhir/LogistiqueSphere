package org.saas.logisphere.fleet.dto;

import java.util.Map;

/**
 * Synthèse de la flotte pour les tableaux de bord.
 *
 * @param byStatus           nombre de véhicules (non archivés) par statut
 * @param total              total des véhicules non archivés
 * @param expiringDocuments  documents expirant sous 30 jours ou expirés
 */
public record FleetSummary(Map<VehicleStatus, Long> byStatus, long total, long expiringDocuments) {
}
