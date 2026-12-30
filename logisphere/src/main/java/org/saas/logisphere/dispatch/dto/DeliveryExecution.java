package org.saas.logisphere.dispatch.dto;

import java.util.UUID;

/** Scoped capability for the currently executing direct delivery under its mission lock. */
public record DeliveryExecution(UUID tenantId, UUID missionId, UUID agencyId, UUID legId, UUID parcelId,
        UUID assignmentId, UUID actorEmployeeId, UUID driverId, boolean loaded, java.time.Instant loadedAt, java.time.Instant departedAt, MissionStatus status, UUID retryOfMissionId) {}
