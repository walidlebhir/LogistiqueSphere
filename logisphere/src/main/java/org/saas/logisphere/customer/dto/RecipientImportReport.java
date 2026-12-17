package org.saas.logisphere.customer.dto;

import java.util.List;

/** Résultat de l'import CSV du carnet de destinataires : créés, doublons ignorés (déduplication), erreurs. */
public record RecipientImportReport(int totalRows, int created, int duplicates, List<ImportError> errors) {
}
