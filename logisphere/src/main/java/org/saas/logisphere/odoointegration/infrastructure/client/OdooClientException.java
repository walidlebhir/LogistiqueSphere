package org.saas.logisphere.odoointegration.infrastructure.client;

/**
 * Échec d'un appel à Odoo. {@code retryable} : erreur transitoire (réseau, délai dépassé, 5xx, 429, Odoo pas
 * encore configuré) à réessayer avec backoff ; sinon refus définitif du contenu (400/422) → l'événement passe
 * DEAD et une alerte est levée. Le message ne contient jamais la clé d'API.
 */
public class OdooClientException extends RuntimeException {

    private final int status;
    private final boolean retryable;

    public OdooClientException(String message, int status, boolean retryable, Throwable cause) {
        super(message, cause);
        this.status = status;
        this.retryable = retryable;
    }

    /** Code HTTP reçu, 0 si Odoo n'a pas répondu (réseau, délai). */
    public int status() {
        return status;
    }

    public boolean retryable() {
        return retryable;
    }
}
