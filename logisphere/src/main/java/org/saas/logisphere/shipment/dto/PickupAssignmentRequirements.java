package org.saas.logisphere.shipment.dto;

import java.math.BigDecimal;

/** Minimal parcel requirements for dispatch; no addresses or contact data. */
public record PickupAssignmentRequirements(BigDecimal weightKg, BigDecimal volumeM3, boolean fragile, boolean regulated) {}
