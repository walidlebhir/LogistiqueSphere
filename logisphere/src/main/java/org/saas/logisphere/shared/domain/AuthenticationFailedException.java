package org.saas.logisphere.shared.domain;

/** Identifiants ou jeton invalides. Message volontairement générique pour ne rien révéler (HTTP 401). */
public class AuthenticationFailedException extends DomainException {

    public AuthenticationFailedException(String message) {
        super(message);
    }
}
