/**
 * Couche anti-corruption vers Odoo : outbox/inbox transactionnelles, idempotence et retries. Aucun accès direct à la base Odoo.
 */
@ApplicationModule(
        displayName = "Odoo integration",
        allowedDependencies = {"shared", "tenant::service", "tenant::dto", "subscription::service", "subscription::dto", "carrier::service", "carrier::dto", "settlement::service", "settlement::dto", "support::service", "support::dto", "payment::dto"})
package org.saas.logisphere.odoointegration;

import org.springframework.modulith.ApplicationModule;
