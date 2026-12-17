/**
 * Commissions LogiFlow et reversements aux transporteurs (montants immuables, ajustements explicites).
 */
@ApplicationModule(
        displayName = "Settlement",
        allowedDependencies = {"shared", "payment::service", "payment::dto", "booking::service", "booking::dto", "shipment::service", "shipment::dto"})
package org.saas.logisphere.settlement;

import org.springframework.modulith.ApplicationModule;
