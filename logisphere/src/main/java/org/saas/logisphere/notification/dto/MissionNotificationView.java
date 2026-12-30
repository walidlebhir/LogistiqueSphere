package org.saas.logisphere.notification.dto;

import java.time.Instant;
import java.util.UUID;

public record MissionNotificationView(UUID id, String templateCode, UUID missionId, Instant createdAt, String failureReason) {}
