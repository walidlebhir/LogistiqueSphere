package org.saas.logisphere.shipment.dto;

import java.time.Instant;
import java.util.UUID;

/** Critères déjà limités au périmètre autorisé par dispatch. */
public record PickupPlanningFilter(UUID agencyId, boolean unassigned, PickupPlanningStatus status,
                                   String zone, String offer, Instant fromInclusive, Instant toExclusive) {}
