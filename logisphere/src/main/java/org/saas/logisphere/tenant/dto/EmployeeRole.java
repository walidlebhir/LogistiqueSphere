package org.saas.logisphere.tenant.dto;

/**
 * Rôles d'un employé dans un tenant transporteur. Public car les autres modules (carrier, fleet, dispatch…)
 * l'utilisent pour exiger un rôle via {@code TenantService.requireMembership}.
 */
public enum EmployeeRole {
    /** Administrateur de l'entreprise : paramètres, employés, profil marketplace. */
    ADMIN,
    SALES,
    DISPATCHER,
    AGENT,
    ACCOUNTANT,
    FLEET_MANAGER,
    DRIVER
}
