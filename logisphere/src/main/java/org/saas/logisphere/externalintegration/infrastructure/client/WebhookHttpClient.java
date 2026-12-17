package org.saas.logisphere.externalintegration.infrastructure.client;

import org.springframework.stereotype.Component;

/**
 * Client HTTP qui envoie les webhooks signés (HMAC avec le secret récupéré depuis le coffre via secretRef) et renvoie le code de réponse.
 * <p>
 * Utilisé par le service du module externalintegration. URL et identifiants viennent de la
 * configuration (variables d'environnement), jamais du code. Les tests utilisent un double,
 * jamais le vrai service.
 */
@Component
class WebhookHttpClient {
}
