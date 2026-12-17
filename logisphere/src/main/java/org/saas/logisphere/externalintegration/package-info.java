/**
 * Webhooks signés et connexions partenaires/e-commerce (références de secrets, jamais de secret en clair).
 */
@ApplicationModule(
        displayName = "External integration",
        allowedDependencies = {"shared", "booking::service", "booking::dto", "shipment::service", "shipment::dto"})
package org.saas.logisphere.externalintegration;

import org.springframework.modulith.ApplicationModule;
