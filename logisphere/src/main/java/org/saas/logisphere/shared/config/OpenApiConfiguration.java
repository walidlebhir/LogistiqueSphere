package org.saas.logisphere.shared.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Description globale du contrat OpenAPI (springdoc) : {@code /v3/api-docs}, {@code /v3/api-docs.yaml},
 * interface {@code /swagger-ui.html}. Le fichier exporté {@code docs/openapi.yaml} sert à générer le client du front.
 * <p>
 * Deux schémas de sécurité : {@code bearerAuth} (JWT de {@code /api/v1/auth/login}, appliqué par défaut)
 * et {@code internalApiKey} (en-tête {@code X-Internal-Api-Key}, routes {@code /internal/**} appelées par Odoo).
 */
@Configuration
class OpenApiConfiguration {

    @Bean
    OpenAPI logisphereOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Logisphere API")
                        .version("v1")
                        .description("""
                                API du backend LogiFlow / logisphere (SaaS des entreprises de transport).
                                Les ressources d'un transporteur sont sous /api/v1/tenants/{tenantId}/... :
                                l'appartenance et le rôle sont vérifiés côté serveur ; un identifiant d'un autre
                                tenant renvoie 404. Les erreurs suivent RFC 9457 (ProblemDetail) avec une propriété
                                `code` stable."""))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT"))
                        .addSecuritySchemes("internalApiKey", new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.HEADER)
                                .name("X-Internal-Api-Key")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
