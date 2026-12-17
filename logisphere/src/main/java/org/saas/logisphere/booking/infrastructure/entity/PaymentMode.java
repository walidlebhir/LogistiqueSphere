package org.saas.logisphere.booking.infrastructure.entity;

/** Règlement du transport d'une réservation. */
public enum PaymentMode {
    /** Paiement en ligne via le PSP (US-CLI-08) : la réservation attend le paiement. */
    ONLINE,
    /** Compte client professionnel facturé périodiquement (US-B2B-06 [À CLARIFIER : contrat]). */
    ON_ACCOUNT
}
