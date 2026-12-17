package org.saas.logisphere.customer.config;

import org.saas.logisphere.customer.service.ApiKeyService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

/**
 * Chaîne de sécurité de l'API publique B2B, évaluée avant la chaîne JWT de l'application :
 * {@code /api/v1/integration/**} n'accepte que les clés d'API des organisations clientes (US-B2B-07/08).
 * Sans état, sans CSRF (pas de cookie), pas de CORS (appels serveur à serveur).
 */
@Configuration
class IntegrationSecurityConfiguration {

    @Bean
    @Order(0)
    SecurityFilterChain integrationApiChain(HttpSecurity http, ApiKeyService apiKeys) throws Exception {
        http
                .securityMatcher("/api/v1/integration/**")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new ApiKeyAuthenticationFilter(apiKeys), AuthorizationFilter.class)
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .exceptionHandling(ex -> ex.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));
        return http.build();
    }
}
