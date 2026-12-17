package org.saas.logisphere.identity.service;

import org.springframework.stereotype.Component;

/**
 * Écoute les événements publics dont le module identity a besoin (sources : aucun pour l'instant).
 * <p>
 * Chaque méthode sera annotée {@code @ApplicationModuleListener} (transaction séparée, après
 * validation de l'émetteur) et devra être idempotente : un événement rejoué ne doit rien dupliquer.
 * Elle appelle une méthode du service ; elle ne modifie jamais directement les données.
 */
@Component
class IdentityEventListener {
}
