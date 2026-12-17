package org.saas.logisphere.odoointegration.service;

import org.saas.logisphere.odoointegration.config.OdooProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Déclenche le relais de l'outbox Odoo toutes les {@code logisphere.odoo.relay-interval} (5 s par défaut).
 * Actif seulement si les jobs planifiés sont activés ({@code logisphere.jobs.enabled}) et si
 * {@code logisphere.odoo.relay-enabled} vaut {@code true}. Plusieurs instances peuvent tourner en même temps :
 * {@code SKIP LOCKED} répartit les événements sans doublon.
 */
@Component
class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OdooIntegrationService service;
    private final OdooProperties properties;

    OutboxRelay(OdooIntegrationService service, OdooProperties properties) {
        this.service = service;
        this.properties = properties;
    }

    @Scheduled(initialDelayString = "${logisphere.odoo.relay-initial-delay:PT10S}",
            fixedDelayString = "${logisphere.odoo.relay-interval:PT5S}")
    void relay() {
        if (!properties.relayEnabled()) {
            return;
        }
        try {
            service.relayDue();
        } catch (RuntimeException e) {
            // Base indisponible, etc. : on journalise et on réessaie au prochain passage (le planificateur continue).
            log.error("Relais de l'outbox Odoo interrompu : {}", e.getMessage(), e);
        }
    }
}
