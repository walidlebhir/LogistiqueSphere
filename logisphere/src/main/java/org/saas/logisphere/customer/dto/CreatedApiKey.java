package org.saas.logisphere.customer.dto;

/**
 * Réponse à la création d'une clé : {@code secret} est la seule occurrence de la valeur en clair ;
 * elle n'est ni stockée ni retrouvable ensuite (US-B2B-07 CA2).
 */
public record CreatedApiKey(ApiKeyView key, String secret) {

    @Override
    public String toString() {
        return "CreatedApiKey[key=" + key + ", secret=***]";
    }
}
