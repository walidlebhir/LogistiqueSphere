package org.saas.logisphere.marketplace.dto;

/**
 * Tri des transporteurs dans la marketplace publique (US-VIS-02 CA1).
 * <ul>
 *   <li>{@code RATING} : meilleure note moyenne d'abord (par défaut) ;</li>
 *   <li>{@code DELAY} : délai minimal annoncé le plus court d'abord ;</li>
 *   <li>{@code NAME} : ordre alphabétique du nom commercial.</li>
 * </ul>
 */
public enum CatalogSort {
    RATING,
    DELAY,
    NAME
}
