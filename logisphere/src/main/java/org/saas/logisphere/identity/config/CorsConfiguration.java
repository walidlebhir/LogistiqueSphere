package org.saas.logisphere.identity.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;

/**
 * CORS des applications React (Business, Marketplace) : liste <b>explicite</b> d'origines par environnement,
 * jamais {@code *}. Variable {@code CORS_ALLOWED_ORIGINS} (séparées par des virgules) ; par défaut les serveurs
 * de développement Vite (5173) et CRA (3000).
 */
@Configuration
class CorsConfiguration {

    @Bean
    CorsConfigurationSource corsConfigurationSource(
            @Value("${logisphere.cors.allowed-origins:http://localhost:5173,http://localhost:3000}") String origins) {
        org.springframework.web.cors.CorsConfiguration config = new org.springframework.web.cors.CorsConfiguration();
        config.setAllowedOrigins(Arrays.stream(origins.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key", "If-Match",
                "X-Correlation-Id", "Accept-Language", "X-Guest-Tracking-Token"));
        config.setExposedHeaders(List.of("Location", "ETag", "Retry-After"));
        config.setMaxAge(Duration.ofHours(1));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
