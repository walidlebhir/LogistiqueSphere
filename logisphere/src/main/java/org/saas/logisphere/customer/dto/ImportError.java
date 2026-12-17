package org.saas.logisphere.customer.dto;

/**
 * Erreur de validation d'une ligne importée (US-B2B-04 CA2).
 *
 * @param line   numéro de ligne dans le fichier (1 = en-têtes, données à partir de 2)
 * @param column nom de la colonne en cause (nul si la ligne entière est concernée)
 * @param reason motif lisible
 */
public record ImportError(int line, String column, String reason) {
}
