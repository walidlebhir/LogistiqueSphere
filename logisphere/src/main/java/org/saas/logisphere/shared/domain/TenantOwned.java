package org.saas.logisphere.shared.domain;

import java.util.UUID;

/**
 * Donnée privée d'un transporteur : porte toujours un tenant_id non nul.
 * Toute requête sur ces données doit être filtrée par le tenant autorisé.
 */
public interface TenantOwned {

    UUID getTenantId();
}
