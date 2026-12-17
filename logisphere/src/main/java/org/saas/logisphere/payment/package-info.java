/**
 * Paiements PSP, remboursements et déduplication des webhooks. Aucune donnée de carte.
 */
@ApplicationModule(
        displayName = "Payment",
        allowedDependencies = {"shared", "booking::service", "booking::dto"})
package org.saas.logisphere.payment;

import org.springframework.modulith.ApplicationModule;
