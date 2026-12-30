package org.saas.logisphere.shipment.dto;

import java.time.Instant;
import java.util.UUID;

/** Operational shipment summary, without contact details or guest tracking credentials. */
public record ShipmentOperationsSummary(UUID id, String trackingNumber, String status, UUID agencyId,
        String originCity, String destinationCity, int parcelCount, Instant createdAt, Instant updatedAt) {}
