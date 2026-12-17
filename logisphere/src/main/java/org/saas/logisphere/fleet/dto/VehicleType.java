package org.saas.logisphere.fleet.dto;

/**
 * Type de véhicule. Détermine la catégorie de permis exigée (RG-FLT-02) :
 * MOTORBIKE → A, VAN (≤ 3,5 t) → B, TRUCK → C, SEMI_TRAILER → CE.
 */
public enum VehicleType {
    MOTORBIKE,
    VAN,
    TRUCK,
    SEMI_TRAILER
}
