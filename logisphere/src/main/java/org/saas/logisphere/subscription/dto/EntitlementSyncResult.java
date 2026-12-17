package org.saas.logisphere.subscription.dto;

import java.util.UUID;

/**
 * Accusé de réception des droits renvoyé à Odoo (US-LFA-07 CA2).
 *
 * @param outcome         APPLIED (nouvelle version appliquée), ALREADY_APPLIED (même version rejouée, sans effet)
 *                        ou STALE_IGNORED (version plus ancienne que celle appliquée, ignorée et journalisée, US-SYS-02)
 * @param receivedVersion version envoyée par Odoo
 * @param currentVersion  version en vigueur côté Spring Boot après traitement
 */
public record EntitlementSyncResult(UUID tenantId, String outcome, int receivedVersion, int currentVersion) {

    public static final String APPLIED = "APPLIED";
    public static final String ALREADY_APPLIED = "ALREADY_APPLIED";
    public static final String STALE_IGNORED = "STALE_IGNORED";
}
