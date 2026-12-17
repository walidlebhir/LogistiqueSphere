package org.saas.logisphere.booking.service;

import org.springframework.stereotype.Component;

/**
 * Écoute les événements publics dont le module booking a besoin (sources : pricing, payment (via événements)).
 * <p>
 * Chaque méthode sera annotée {@code @ApplicationModuleListener} (transaction séparée, après
 * validation de l'émetteur) et devra être idempotente : un événement rejoué ne doit rien dupliquer.
 * Elle appelle une méthode du service ; elle ne modifie jamais directement les données.
 */
@Component
class BookingEventListener {
}
