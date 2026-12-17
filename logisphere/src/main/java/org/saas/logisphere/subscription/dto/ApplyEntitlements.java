package org.saas.logisphere.subscription.dto;

import java.time.Instant;
import java.util.Map;

/** Commande : appliquer une version des droits reçue d'Odoo (voir {@link EntitlementsRequest}). */
public record ApplyEntitlements(int entitlementVersion, String odooSubscriptionRef, String planCode, String status,
                                Map<String, Boolean> features, Map<String, Long> quotas,
                                Instant validFrom, Instant validTo, Instant graceUntil) {
}
