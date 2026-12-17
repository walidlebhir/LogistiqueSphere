/**
 * Droits techniques synchronisés depuis Odoo et quotas consommés, contrôlés côté serveur.
 */
@ApplicationModule(
        displayName = "Subscription",
        allowedDependencies = {"shared", "tenant::service", "tenant::dto"})
package org.saas.logisphere.subscription;

import org.springframework.modulith.ApplicationModule;
