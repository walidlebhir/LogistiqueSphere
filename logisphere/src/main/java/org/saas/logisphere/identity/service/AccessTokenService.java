package org.saas.logisphere.identity.service;

import org.saas.logisphere.identity.config.AuthenticationPolicy;
import org.saas.logisphere.identity.config.SecurityProperties;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/**
 * Signe les JWT d'accès (HS256). Le jeton ne contient que l'identité (sub = id utilisateur, email) :
 * tenants et rôles sont relus en base à chaque requête, donc une révocation de rôle est immédiate.
 */
@Component
public class AccessTokenService {

    /** Jeton d'accès signé et sa date d'expiration. */
    public record AccessToken(String value, Instant expiresAt) {
    }


    private final JwtEncoder encoder;
    private final SecurityProperties properties;
    private final AuthenticationPolicy policy;
    private final Clock clock;

    AccessTokenService(JwtEncoder encoder, SecurityProperties properties, AuthenticationPolicy policy, Clock clock) {
        this.encoder = encoder;
        this.properties = properties;
        this.policy = policy;
        this.clock = clock;
    }
    public AccessToken issue(UUID userId, String email) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(policy.accessTokenTtl());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.jwtIssuer())
                .subject(userId.toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .id(UUID.randomUUID().toString())
                .claim("email", email)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String value = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new AccessToken(value, expiresAt);
    }
}
