/**
 * Chauffeurs rattachés à un employé du tenant : permis, catégories, compétences, disponibilité et service.
 * <p>
 * Dépendances : tenant (appartenance, rôles, fiches employés), fleet (véhicule du service, compatibilité permis).
 */
@ApplicationModule(
        displayName = "Driver",
        allowedDependencies = {"shared", "tenant::service", "tenant::dto", "fleet::service", "fleet::dto"})
package org.saas.logisphere.driver;

import org.springframework.modulith.ApplicationModule;
