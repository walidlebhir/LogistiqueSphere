package org.saas.logisphere.marketplace.infrastructure.entity;

/** Traitement des nouvelles demandes d'une offre (spec 04 US-ADM-06 CA1). */
public enum AcceptanceMode {
    /** Confirmée dès la création (zone couverte, limites respectées). */
    AUTO,
    /** File du commercial, avec délai de réponse (SLA). */
    MANUAL
}
