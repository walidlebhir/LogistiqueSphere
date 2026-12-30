package org.saas.logisphere.dispatch.dto;

import java.time.Instant;
import java.util.UUID;

/** Durable in-app notification to the specific assigned driver; only mission identifiers. */
public record PickupDriverNotification(UUID tenantId, UUID recipientUserId, UUID missionId,
                                       UUID assignmentId, String templateCode, Instant occurredAt) {}
