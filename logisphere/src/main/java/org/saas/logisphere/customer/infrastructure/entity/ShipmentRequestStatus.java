package org.saas.logisphere.customer.infrastructure.entity;

/**
 * Cycle de vie d'une demande d'expédition B2B (avant la réservation chez le transporteur).
 * <pre>
 * READY ──(réservation créée par le moteur de réservation)──► BOOKED
 *   └──(annulée par l'organisation)──► CANCELLED
 * </pre>
 * BOOKED et CANCELLED sont finaux.
 */
public enum ShipmentRequestStatus {
    READY,
    BOOKED,
    CANCELLED
}
