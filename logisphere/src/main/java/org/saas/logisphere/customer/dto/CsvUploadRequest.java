package org.saas.logisphere.customer.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Fichier CSV envoyé en JSON (texte UTF-8, séparateur « , » ou « ; », première ligne = en-têtes).
 * Taille bornée à 2 Mo de texte pour protéger le serveur.
 */
public record CsvUploadRequest(@Size(max = 255) String fileName,
                               @NotBlank @Size(max = CsvUploadRequest.MAX_CHARS) String content) {

    public static final int MAX_CHARS = 2_000_000;
}
