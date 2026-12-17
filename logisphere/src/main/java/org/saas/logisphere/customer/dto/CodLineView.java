package org.saas.logisphere.customer.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Suivi d'un montant contre-remboursement (US-B2B-12).
 *
 * @param codStatus TO_COLLECT (à collecter), COLLECTED (collecté), REMITTED (reversé)
 * @param remittedAt date de reversement (renseignée quand le règlement transporteur est reversé)
 */
public record CodLineView(UUID shipmentRequestId, String orderReference, String recipientName, String city,
                          BigDecimal amount, String currency, String requestStatus, String codStatus,
                          UUID bookingId, Instant createdAt, Instant remittedAt) {
}
