package org.saas.logisphere.tenant.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Fiche d'un tenant. {@code suspensionReason} : motif de la suspension en cours (UNPAID, NON_COMPLIANCE,
 * SANCTION, OTHER), {@code null} si le tenant n'est pas suspendu.
 */
public record TenantView(UUID id, String name, String status, String odooRef, String rejectionReason,
                  Instant submittedAt, Instant activatedAt, String defaultCurrency, String timezone,
                  String defaultLocale, boolean autoAcceptBookings, String suspensionReason) {
}
