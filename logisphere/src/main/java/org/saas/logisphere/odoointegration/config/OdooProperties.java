package org.saas.logisphere.odoointegration.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Configuration de l'envoi Spring Boot → Odoo ({@code logisphere.odoo.*}). Aucune valeur secrète dans le code :
 * la clé vient de {@code ODOO_API_KEY} (par défaut la clé interne partagée {@code INTERNAL_API_KEY}).
 *
 * @param baseUrl        URL du serveur Odoo (ex. {@code http://localhost:8069})
 * @param apiKey         clé envoyée dans l'en-tête {@code X-LogiFlow-Api-Key}, vérifiée par Odoo en temps constant
 * @param database       base Odoo ciblée (en-tête {@code X-Odoo-Database}) ; vide si Odoo n'a qu'une base
 * @param connectTimeout délai maximal d'ouverture de connexion
 * @param readTimeout    délai maximal d'attente de la réponse
 * @param relayEnabled   active le relais planifié (désactivé dans les tests et sur les instances secondaires)
 * @param batchSize      nombre maximal d'événements réservés par passage
 * @param lease          durée de réservation d'un événement pendant son envoi (reprise si l'instance tombe)
 */
@ConfigurationProperties("logisphere.odoo")
public record OdooProperties(String baseUrl, String apiKey, String database, Duration connectTimeout,
                             Duration readTimeout, Boolean relayEnabled, Integer batchSize, Duration lease) {

    public OdooProperties {
        baseUrl = baseUrl == null || baseUrl.isBlank() ? "http://localhost:8069" : stripTrailingSlash(baseUrl.trim());
        database = database == null || database.isBlank() ? null : database.trim();
        connectTimeout = connectTimeout == null ? Duration.ofSeconds(2) : connectTimeout;
        readTimeout = readTimeout == null ? Duration.ofSeconds(10) : readTimeout;
        relayEnabled = relayEnabled == null || relayEnabled;
        batchSize = batchSize == null || batchSize < 1 ? 50 : Math.min(batchSize, 500);
        lease = lease == null ? Duration.ofMinutes(2) : lease;
    }

    public boolean hasApiKey() {
        return apiKey != null && !apiKey.isBlank();
    }

    private static String stripTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    /** Jamais la clé dans les logs ni dans {@code toString()}. */
    @Override
    public String toString() {
        return "OdooProperties[baseUrl=" + baseUrl + ", database=" + database + ", apiKey=" + (hasApiKey() ? "***" : "<vide>")
                + ", relayEnabled=" + relayEnabled + ", batchSize=" + batchSize + "]";
    }
}
