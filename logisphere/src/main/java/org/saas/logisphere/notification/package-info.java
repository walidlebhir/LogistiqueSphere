/**
 * Notifications email/SMS/push, préférences et tentatives d'envoi sans doublon.
 */
@ApplicationModule(
        displayName = "Notification",
        allowedDependencies = {"shared", "identity::service", "identity::dto", "tenant::service", "tenant::dto", "dispatch::dto", "tracking::dto", "shipment::dto", "shipment::service"})
package org.saas.logisphere.notification;

import org.springframework.modulith.ApplicationModule;
