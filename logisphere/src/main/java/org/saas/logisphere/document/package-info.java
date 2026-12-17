/**
 * Métadonnées de documents stockés dans un stockage objet privé.
 */
@ApplicationModule(
        displayName = "Document",
        allowedDependencies = {"shared", "tenant::service", "tenant::dto"})
package org.saas.logisphere.document;

import org.springframework.modulith.ApplicationModule;
