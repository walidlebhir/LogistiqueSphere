package org.saas.logisphere.identity.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

/**
 * Deux chaînes de sécurité sans état :
 * <ol>
 *   <li>{@code /internal/**} : appels système d'Odoo, authentifiés par clé d'API (INTERNAL_API_KEY) ;</li>
 *   <li>tout le reste : JWT HS256 émis par ce backend ({@code /api/v1/auth/login}).</li>
 * </ol>
 * L'appartenance au tenant et le rôle sont vérifiés côté serveur dans chaque service :
 * un tenant_id transmis par le client n'est jamais considéré comme autorisé.
 */
@Configuration
@EnableConfigurationProperties({SecurityProperties.class, AuthenticationPolicy.class})
class SecurityConfiguration {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    @Order(1)
    SecurityFilterChain internalApiChain(HttpSecurity http, SecurityProperties properties) throws Exception {
        http
                .securityMatcher("/internal/**")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new InternalApiKeyFilter(properties.internalApiKey()), AuthorizationFilter.class)
                .authorizeHttpRequests(auth -> auth.anyRequest().hasRole(InternalApiKeyFilter.ROLE))
                .exceptionHandling(ex -> ex.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));
        return http.build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain applicationChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                // CORS : origines autorisées définies dans CorsConfiguration (préflight OPTIONS accepté sans jeton).
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                        .requestMatchers("/v3/api-docs", "/v3/api-docs/**", "/v3/api-docs.yaml", "/swagger-ui/**",
                                "/swagger-ui.html").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/auth/login", "/api/v1/auth/refresh", "/api/v1/auth/logout",
                                "/api/v1/auth/activate",
                                "/api/v1/customers/register/individual", "/api/v1/customers/register/business",
                                "/api/v1/carriers/register").permitAll()
                        // Marketplace publique (spec 01) : consultation des transporteurs sans compte, en lecture seule.
                        .requestMatchers(HttpMethod.GET, "/api/v1/public/marketplace/**", "/api/v1/public/tracking", "/api/v1/public/tracking/guest").permitAll()
                        .requestMatchers("/error").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()));
        return http.build();
    }
}
