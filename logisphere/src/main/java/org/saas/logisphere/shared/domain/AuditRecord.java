package org.saas.logisphere.shared.domain;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Événement « action sensible à journaliser » (RG-TR-60), publié par n'importe quel module avec
 * {@code ApplicationEventPublisher.publishEvent(...)} et enregistré par le module audit
 * <b>dans la même transaction</b> : si l'action métier est annulée, la trace l'est aussi.
 * <p>
 * Placé dans le noyau partagé pour que les modules métier n'aient pas à dépendre du module audit.
 *
 * @param tenantId    tenant concerné (nul pour une action globale)
 * @param actorUserId utilisateur à l'origine de l'action (nul pour une action système)
 * @param action      code de l'action, ex. {@code VEHICLE_REGISTERED}, {@code DRIVER_ASSIGNED}
 * @param entityType  type de la ressource, ex. {@code VEHICLE}
 * @param entityId    identifiant de la ressource
 * @param details     détails non sensibles (jamais de mot de passe, jeton, IBAN…)
 */
public record AuditRecord(UUID tenantId, UUID actorUserId, String action, String entityType, UUID entityId,
                          Map<String, Object> details) {

    public AuditRecord {
        Objects.requireNonNull(action, "action");
        details = details == null ? Map.of() : Map.copyOf(details);
    }

    public static AuditRecord of(UUID tenantId, UUID actorUserId, String action, String entityType, UUID entityId) {
        return new AuditRecord(tenantId, actorUserId, action, entityType, entityId, Map.of());
    }
}
