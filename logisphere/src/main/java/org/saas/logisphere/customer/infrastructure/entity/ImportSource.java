package org.saas.logisphere.customer.infrastructure.entity;

/**
 * Canal d'arrivée d'une demande d'expédition B2B : fichier CSV, API publique, ou saisie unitaire d'un colis
 * dans l'espace pro (MANUAL, V34). Un lot d'import n'est jamais MANUAL.
 */
public enum ImportSource {
    CSV,
    API,
    MANUAL
}
