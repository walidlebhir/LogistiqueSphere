/**
 * Espaces SaaS des transporteurs (provisionnés par Odoo) et appartenance des employés.
 */
@ApplicationModule(
        displayName = "Tenant",
        allowedDependencies = {"shared", "identity::service", "identity::dto"})
package org.saas.logisphere.tenant;

import org.springframework.modulith.ApplicationModule;
