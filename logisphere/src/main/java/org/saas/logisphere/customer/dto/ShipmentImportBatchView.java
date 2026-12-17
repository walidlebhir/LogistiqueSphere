package org.saas.logisphere.customer.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Lot d'import et son rapport de validation (compteurs + erreurs ligne/colonne/motif). */
public record ShipmentImportBatchView(UUID id, String source, String fileName, String carrierStrategy,
                                      UUID carrierTenantId, int totalRows, int createdRows, int duplicateRows,
                                      int errorRows, String status, List<ImportError> errors, Instant createdAt) {
}
