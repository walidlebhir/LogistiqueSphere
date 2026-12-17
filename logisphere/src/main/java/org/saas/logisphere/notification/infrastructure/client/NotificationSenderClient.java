package org.saas.logisphere.notification.infrastructure.client;

import org.springframework.stereotype.Component;

/**
 * Client des fournisseurs d'envoi (email, SMS, push). Chaque canal pourra avoir sa propre implémentation.
 * <p>
 * Utilisé par le service du module notification. URL et identifiants viennent de la
 * configuration (variables d'environnement), jamais du code. Les tests utilisent un double,
 * jamais le vrai service.
 */
@Component
class NotificationSenderClient {
}
