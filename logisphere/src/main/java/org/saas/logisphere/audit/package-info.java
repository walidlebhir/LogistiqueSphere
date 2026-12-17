/**
 * Journal d'audit des actions sensibles (ajout seul, RG-TR-60).
 * <p>
 * Les modules métier publient un {@code shared.domain.AuditRecord} ; ce module l'enregistre dans la même transaction.
 * La consultation est réservée aux ADMIN du tenant (vérifié via le module tenant).
 */
@ApplicationModule(
        displayName = "Audit",
        allowedDependencies = {"shared", "tenant::service", "tenant::dto"})
package org.saas.logisphere.audit;

import org.springframework.modulith.ApplicationModule;
