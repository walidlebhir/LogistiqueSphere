package org.saas.logisphere.subscription.dto;

import java.util.List;
import java.util.UUID;

/**
 * Consommation d'un tenant comparée à ses quotas, lue par Odoo ({@code GET /internal/tenants/{id}/usage},
 * spéc. 12 US-LFA-11). Les cinq métriques sont toujours présentes (0 si rien n'a encore été consommé).
 *
 * @param planCode           plan en vigueur, {@code null} si aucun droit n'a encore été synchronisé
 * @param entitlementVersion version des droits en vigueur, {@code null} si aucune
 */
public record TenantUsageView(UUID tenantId, String planCode, Integer entitlementVersion, String entitlementStatus,
                              List<QuotaUsageView> quotas) {
}
