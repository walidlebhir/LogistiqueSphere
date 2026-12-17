package org.saas.logisphere.customer.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Tableau de bord de l'organisation sur une période (US-B2B-11), calculé sur ses demandes d'expédition.
 *
 * @param byStatus     nombre de demandes par statut (READY, BOOKED, CANCELLED)
 * @param bySource     nombre de demandes par canal (CSV, API)
 * @param perDay       volume quotidien
 * @param codToCollect montants contre-remboursement à encaisser, par devise (demandes non annulées)
 * @param declaredValue valeur déclarée totale, par devise
 */
public record B2bDashboardView(LocalDate from, LocalDate to, long totalRequests, Map<String, Long> byStatus,
                               Map<String, Long> bySource, List<DailyVolume> perDay,
                               List<AmountByCurrency> codToCollect, List<AmountByCurrency> declaredValue,
                               long importBatches, long importErrors) {

    /** Volume d'un jour (date dans le fuseau Africa/Casablanca). */
    public record DailyVolume(LocalDate date, long count) {
    }

    /** Somme par devise (jamais de somme de devises différentes, RG-TR-30). */
    public record AmountByCurrency(String currency, BigDecimal amount, long count) {
    }
}
