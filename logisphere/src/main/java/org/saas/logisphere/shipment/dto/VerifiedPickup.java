package org.saas.logisphere.shipment.dto;

import java.util.UUID;

/** Verified linked shipment and expected parcel; no contact information. */
public record VerifiedPickup(UUID shipmentId, UUID parcelId, UUID transportLegId) {}
