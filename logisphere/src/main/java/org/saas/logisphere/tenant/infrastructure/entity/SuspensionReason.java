package org.saas.logisphere.tenant.infrastructure.entity;

/** Motifs de suspension d'un tenant décidés par l'exploitant dans Odoo (spéc. 12, US-LFA-08). */
public enum SuspensionReason {
    /** Abonnement impayé. */
    UNPAID,
    /** Document de conformité expiré ou refusé. */
    NON_COMPLIANCE,
    /** Sanction après signalements (marketplace). */
    SANCTION,
    /** Autre motif (saisi dans Odoo). */
    OTHER
}
