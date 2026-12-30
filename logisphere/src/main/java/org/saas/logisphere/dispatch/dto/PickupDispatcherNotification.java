package org.saas.logisphere.dispatch.dto;

import java.time.Instant;
import java.util.UUID;

/** Private, transactionally recorded alert for the employee who assigned a pickup. */
public record PickupDispatcherNotification(UUID tenantId, UUID recipientUserId, UUID missionId,
        UUID assignmentId, String templateCode, Instant occurredAt, String failureReason) {}
