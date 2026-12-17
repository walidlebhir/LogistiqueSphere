package org.saas.logisphere.identity.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Implémentation de développement : écrit le lien d'activation dans les logs au lieu d'envoyer un email.
 * À remplacer par un envoi via le module notification (fournisseur email) avant la production.
 */
@Component
public class ActivationLinkSender {

    private static final Logger log = LoggerFactory.getLogger(ActivationLinkSender.class);

    private final String activationUrl;

    ActivationLinkSender(@Value("${logisphere.auth.activation-url:http://localhost:3000/activate}") String activationUrl) {
        this.activationUrl = activationUrl;
    }
    public void sendActivationLink(String email, String rawToken, Instant expiresAt) {
        log.info("[DEV] Lien d'activation pour {} (expire {}) : {}?token={}", email, expiresAt, activationUrl, rawToken);
    }
}
