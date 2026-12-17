package org.saas.logisphere.subscription.infrastructure.entity;

/** Statut commercial reçu d'Odoo (source de vérité) ; non recalculé localement. */
public enum EntitlementStatus {
    TRIAL,
    ACTIVE,
    PAST_DUE,
    SUSPENDED,
    CANCELLED
}
