package org.saas.logisphere.identity.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Règles d'authentification configurables ({@code logisphere.auth.*}).
 *
 * @param accessTokenTtl     durée de vie du JWT d'accès
 * @param refreshTokenTtl    durée de vie du jeton de rafraîchissement
 * @param activationTokenTtl durée de validité d'un lien d'activation
 * @param maxFailedLogins    échecs consécutifs avant verrouillage temporaire
 * @param lockDuration       durée du verrouillage
 */
@ConfigurationProperties("logisphere.auth")
public record AuthenticationPolicy(
        @DefaultValue("15m") Duration accessTokenTtl,
        @DefaultValue("30d") Duration refreshTokenTtl,
        @DefaultValue("7d") Duration activationTokenTtl,
        @DefaultValue("5") int maxFailedLogins,
        @DefaultValue("15m") Duration lockDuration) {
}
