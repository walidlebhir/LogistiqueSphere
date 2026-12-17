/**
 * Comptes utilisateurs globaux liés au fournisseur OIDC (sujet externe). Aucun mot de passe stocké.
 */
@ApplicationModule(
        displayName = "Identity",
        allowedDependencies = {"shared"})
package org.saas.logisphere.identity;

import org.springframework.modulith.ApplicationModule;
