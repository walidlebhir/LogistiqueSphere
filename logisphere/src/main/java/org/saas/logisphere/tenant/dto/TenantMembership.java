package org.saas.logisphere.tenant.dto;

import java.util.UUID;

/**
 * Appartenance vérifiée en base d'un utilisateur à un tenant (résultat de {@code TenantService.requireMembership}).
 *
 * @param employeeId identifiant de la fiche employé : sert aux autres modules pour relier une action
 *                   (affectation, déclaration d'incident) à l'employé qui l'a faite
 */
public record TenantMembership(UUID tenantId, UUID userId, EmployeeRole role, UUID agencyId, String tenantStatus,
                               UUID employeeId) {

    /** Vrai si l'employé a l'un des rôles donnés (ADMIN compris s'il est listé). */
    public boolean hasAnyRole(EmployeeRole... roles) {
        for (EmployeeRole r : roles) {
            if (r == role) {
                return true;
            }
        }
        return false;
    }
}
