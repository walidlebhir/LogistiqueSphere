package org.saas.logisphere.shared.web;

import org.saas.logisphere.shared.domain.AuthenticationFailedException;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

/** Lit l'identifiant de l'utilisateur authentifié dans le JWT (claim {@code sub}). */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static UUID id(Jwt jwt) {
        if (jwt == null) {
            throw new AuthenticationFailedException("Authentification requise");
        }
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException e) {
            throw new AuthenticationFailedException("Jeton invalide");
        }
    }
}
