package org.saas.logisphere.identity.dto;

import java.time.Instant;
import java.util.UUID;

public record AuthTokens(String tokenType, String accessToken, Instant accessTokenExpiresAt,
                  String refreshToken, Instant refreshTokenExpiresAt) {

    @Override
    public String toString() {
        return "AuthTokens[***]";
    }
}
