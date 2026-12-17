package org.saas.logisphere.pricing.dto;

import java.time.Instant;
import java.util.UUID;

/** Devis enregistré et accepté pour une réservation : montants figés et snapshot JSON (RG-TR-33). */
public record IssuedQuote(UUID quoteId, QuoteBreakdown breakdown, Instant validUntil, String snapshotJson) {
}
