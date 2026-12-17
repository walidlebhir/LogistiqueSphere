package org.saas.logisphere.odoointegration.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Active la configuration {@code logisphere.odoo.*} du module odoointegration. */
@Configuration
@EnableConfigurationProperties(OdooProperties.class)
class OdooIntegrationConfiguration {
}
