/**
 * Profil public du transporteur, agences, hubs et zones de couverture.
 */
@ApplicationModule(
        displayName = "Carrier",
        allowedDependencies = {"shared", "tenant::service", "tenant::dto", "identity::service", "identity::dto"})
package org.saas.logisphere.carrier;

import org.springframework.modulith.ApplicationModule;
