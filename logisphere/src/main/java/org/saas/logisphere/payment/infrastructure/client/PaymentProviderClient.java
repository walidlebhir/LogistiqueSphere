package org.saas.logisphere.payment.infrastructure.client;

import org.springframework.stereotype.Component;

/**
 * Client du prestataire de paiement (PSP) : création de paiement, capture, remboursement, vérification de signature des webhooks. Aucune donnée de carte ne transite par le backend.
 * <p>
 * Utilisé par le service du module payment. URL et identifiants viennent de la
 * configuration (variables d'environnement), jamais du code. Les tests utilisent un double,
 * jamais le vrai service.
 */
@Component
class PaymentProviderClient {
}
