package org.saas.logisphere.customer.infrastructure.entity;

/**
 * Appartenance d'un client à son organisation B2B. Un membre retiré ({@code REMOVED}) garde sa ligne
 * (ses réservations y font référence et restent à l'organisation, US-B2B-02 CA2) mais perd tout accès.
 */
public enum MembershipStatus {
    ACTIVE,
    REMOVED
}
