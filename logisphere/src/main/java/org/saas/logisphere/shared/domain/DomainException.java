package org.saas.logisphere.shared.domain;

/**
 * Violation d'une règle métier (HTTP 422 par défaut).
 * <p>
 * {@link #getCode()} est un code stable (ex. {@code LICENSE_EXPIRED}) renvoyé dans la propriété {@code code}
 * du ProblemDetail : le front affiche un message traduit sans analyser le texte de {@code detail}.
 */
public class DomainException extends RuntimeException {

    private final String code;

    public DomainException(String message) {
        this(null, message);
    }

    public DomainException(String code, String message) {
        super(message);
        this.code = code;
    }

    /** Code d'erreur stable, ou {@code null} si l'exception n'en précise pas (le gestionnaire en choisit un générique). */
    public String getCode() {
        return code;
    }
}
