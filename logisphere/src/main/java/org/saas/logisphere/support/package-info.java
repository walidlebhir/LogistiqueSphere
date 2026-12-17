/**
 * Références vers les tickets Odoo Helpdesk (Odoo reste propriétaire des tickets).
 */
@ApplicationModule(
        displayName = "Support",
        allowedDependencies = {"shared", "tenant::service", "tenant::dto", "customer::service", "customer::dto", "shipment::service", "shipment::dto"})
package org.saas.logisphere.support;

import org.springframework.modulith.ApplicationModule;
