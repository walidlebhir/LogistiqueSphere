package org.saas.logisphere.customer.dto;

import java.util.Set;
import java.util.UUID;

/**
 * Appelant authentifié par clé d'API : il agit uniquement pour son organisation (RG-B2B-04).
 *
 * @param keyId          identifiant de la clé (journalisé, jamais sa valeur, RG-B2B-05)
 * @param organizationId organisation propriétaire
 * @param scopes         droits accordés
 */
public record ApiKeyPrincipal(UUID keyId, UUID organizationId, Set<String> scopes) {

    public boolean has(String scope) {
        return scopes.contains(scope);
    }
}
