package org.saas.logisphere.booking.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Refus automatique des demandes sans réponse à l'échéance SLA (spec 04 US-ADM-06 CA2). Traite par lots de
 * {@value #BATCH} dans des transactions séparées (courtes) jusqu'à épuisement ; {@code SKIP LOCKED} évite d'attendre
 * une demande qu'un commercial est en train de traiter et permet plusieurs instances.
 */
@Component
class BookingSlaJob {

    private static final Logger LOG = LoggerFactory.getLogger(BookingSlaJob.class);
    static final int BATCH = 50;
    private static final int MAX_BATCHES = 20;

    private final BookingService bookings;

    BookingSlaJob(BookingService bookings) {
        this.bookings = bookings;
    }

    @Scheduled(initialDelayString = "${logisphere.jobs.booking-sla-initial-delay:PT30S}",
            fixedDelayString = "${logisphere.jobs.booking-sla-interval:PT1M}")
    void rejectOverdue() {
        int total = 0;
        for (int i = 0; i < MAX_BATCHES; i++) {
            int done = bookings.expireOverdue(BATCH);
            total += done;
            if (done < BATCH) {
                break;
            }
        }
        if (total > 0) {
            LOG.info("{} demande(s) de réservation refusée(s) automatiquement (SLA dépassé)", total);
        }
    }
}
