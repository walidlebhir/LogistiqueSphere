package org.saas.logisphere.tenant.service;

import org.saas.logisphere.tenant.dto.EmployeeRole;

import java.util.Collection;

/**
 * Règles du domaine tenant indépendantes de la persistance. Java pur.
 */
public final class TenantRoles {

    /**
     * Un rôle est autorisé s'il figure dans la liste demandée. ADMIN est toujours autorisé ;
     * une liste vide signifie « tout employé actif ».
     */
    public boolean isAllowed(EmployeeRole role, Collection<EmployeeRole> allowedRoles) {
        return role == EmployeeRole.ADMIN || allowedRoles.isEmpty() || allowedRoles.contains(role);
    }
}
