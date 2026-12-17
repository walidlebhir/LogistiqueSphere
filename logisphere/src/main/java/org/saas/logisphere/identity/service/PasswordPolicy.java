package org.saas.logisphere.identity.service;

import org.saas.logisphere.shared.domain.DomainException;

/**
 * Règles du domaine identity indépendantes de la technique : politique de mot de passe.
 * Java pur : aucune annotation Spring.
 */
public final class PasswordPolicy {

    public static final int MIN_PASSWORD_LENGTH = 10;
    public static final int MAX_PASSWORD_LENGTH = 72; // limite BCrypt

    /** Au moins 10 caractères, une lettre et un chiffre ; pas plus de 72 octets (limite BCrypt). */
    public void validatePassword(String password, String email) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new DomainException("Le mot de passe doit contenir au moins " + MIN_PASSWORD_LENGTH + " caractères");
        }
        if (password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAX_PASSWORD_LENGTH) {
            throw new DomainException("Le mot de passe est trop long");
        }
        if (!password.matches(".*\\p{L}.*") || !password.matches(".*\\d.*")) {
            throw new DomainException("Le mot de passe doit contenir au moins une lettre et un chiffre");
        }
        if (email != null && password.equalsIgnoreCase(email)) {
            throw new DomainException("Le mot de passe ne doit pas être l'email");
        }
    }
}
