package org.saas.logisphere.identity.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.nio.charset.StandardCharsets;

/**
 * Secrets et paramètres de sécurité ({@code logisphere.security.*}), fournis par variables d'environnement.
 * L'application refuse de démarrer si un secret manque ou est trop court : aucun secret par défaut.
 *
 * @param jwtSecret      clé HMAC-SHA256 de signature des JWT (variable JWT_SECRET, au moins 32 octets)
 * @param jwtIssuer      valeur du claim {@code iss}
 * @param internalApiKey clé partagée avec Odoo pour {@code /internal/**} (variable INTERNAL_API_KEY, au moins 32 octets)
 */
@ConfigurationProperties("logisphere.security")
public record SecurityProperties(String jwtSecret, @DefaultValue("logisphere") String jwtIssuer, String internalApiKey) {

    private static final int MIN_SECRET_BYTES = 32;

    public SecurityProperties {
        requireSecret(jwtSecret, "JWT_SECRET");
        requireSecret(internalApiKey, "INTERNAL_API_KEY");
    }

    private static void requireSecret(String value, String envName) {
        if (value == null || value.isBlank() || value.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "La variable d'environnement " + envName + " doit contenir au moins " + MIN_SECRET_BYTES + " octets");
        }
    }

    @Override
    public String toString() {
        return "SecurityProperties[jwtIssuer=" + jwtIssuer + ", secrets=***]";
    }
}
