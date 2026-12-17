package org.saas.logisphere.odoointegration.dto;

/** Nombre d'événements par statut : un nombre de DEAD supérieur à zéro doit déclencher une intervention. */
public record OutboxStats(long pending, long failed, long dead, long sent) {
}
