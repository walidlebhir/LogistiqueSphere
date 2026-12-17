package org.saas.logisphere.customer.infrastructure.entity;

/**
 * Choix du transporteur pour un lot (US-B2B-04 CA3) : un transporteur imposé pour tout le lot,
 * ou l'offre compatible la moins chère choisie ligne par ligne par le moteur de réservation.
 */
public enum CarrierStrategy {
    CHEAPEST,
    FIXED_CARRIER
}
