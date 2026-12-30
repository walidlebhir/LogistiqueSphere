package org.saas.logisphere.dispatch.dto;

import java.util.UUID;

/** Execution capability obtained only under the mission lock from an authenticated driver's assignment. */
public record PickupExecution(UUID tenantId, UUID missionId, UUID agencyId, UUID legId, UUID parcelId,
        UUID assignmentId, UUID actorEmployeeId, UUID driverId, MissionStatus status) {}
