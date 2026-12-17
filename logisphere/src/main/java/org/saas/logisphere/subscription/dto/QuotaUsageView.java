package org.saas.logisphere.subscription.dto;

import java.time.LocalDate;

/**
 * Consommation d'un quota (jauges du tableau de bord admin, US-ADM-07).
 *
 * @param metric      USERS, VEHICLES, SHIPMENTS, API_CALLS, AI_TOKENS
 * @param limit       limite de l'offre, {@code null} = illimité
 * @param percentUsed pourcentage consommé (0 si illimité) ; alerte à 80 % et 100 % (règles transverses §8)
 */
public record QuotaUsageView(String metric, long used, Long limit, int percentUsed, LocalDate periodStart,
                             LocalDate periodEnd) {
}
