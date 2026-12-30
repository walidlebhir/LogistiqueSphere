package org.saas.logisphere.shipment.dto;

import java.util.UUID;

/** Identifiants vérifiés par le module shipment dans la transaction de planification. */
public record LinkedPickup(UUID agencyId, UUID parcelId, UUID legId, String trackingNumber) {}
