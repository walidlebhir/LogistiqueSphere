/**
 * Documents et statut douaniers des expéditions internationales (sans garantie de conformité).
 */
@ApplicationModule(
        displayName = "Customs",
        allowedDependencies = {"shared", "shipment::service", "shipment::dto"})
package org.saas.logisphere.customs;

import org.springframework.modulith.ApplicationModule;
