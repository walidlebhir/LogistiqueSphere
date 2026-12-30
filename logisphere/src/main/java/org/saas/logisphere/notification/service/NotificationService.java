package org.saas.logisphere.notification.service;

import org.saas.logisphere.dispatch.dto.PickupDriverNotification;
import org.saas.logisphere.notification.dto.MissionNotificationView;
import org.saas.logisphere.notification.infrastructure.entity.Notification;
import org.saas.logisphere.notification.infrastructure.entity.NotificationChannel;
import org.saas.logisphere.notification.infrastructure.repository.NotificationRepository;
import org.saas.logisphere.tenant.dto.EmployeeRole;
import org.saas.logisphere.tenant.service.TenantService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.UUID;

@Service
public class NotificationService {
    private final NotificationRepository notifications;
    private final TenantService tenants;
    private final JsonMapper json = JsonMapper.builder().build();

    NotificationService(NotificationRepository notifications, TenantService tenants) {
        this.notifications = notifications;
        this.tenants = tenants;
    }

    /** The inbox entry commits atomically with the assignment/cancellation, without external I/O. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordPickup(PickupDriverNotification event) {
        record(event.tenantId(), event.recipientUserId(), event.missionId(), event.assignmentId(), event.templateCode(), event.occurredAt(), null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordDispatcher(org.saas.logisphere.dispatch.dto.PickupDispatcherNotification event) {
        record(event.tenantId(), event.recipientUserId(), event.missionId(), event.assignmentId(), event.templateCode(), event.occurredAt(), event.failureReason());
    }

    private void record(UUID tenant, UUID recipient, UUID mission, UUID assignment, String template, java.time.Instant at, String failureReason) {
        String key = "pickup:" + template + ":" + assignment + ":" + recipient;
        if (notifications.existsByDeduplicationKey(key)) return;
        var payload = json.createObjectNode().put("missionId", mission.toString());
        if (failureReason != null) payload.put("failureReason", failureReason);
        var notification = Notification.request(recipient, tenant, NotificationChannel.IN_APP,
                template, payload.toString(), key);
        notification.markSent(at); // Available in the in-app inbox, not external push delivery.
        notifications.save(notification);
    }

    @Transactional(readOnly = true)
    public List<MissionNotificationView> mine(UUID userId, UUID tenantId) {
        if (tenants.requireMembership(tenantId, userId, EmployeeRole.DRIVER).role() != EmployeeRole.DRIVER) {
            throw new org.saas.logisphere.shared.domain.ForbiddenOperationException("Espace chauffeur uniquement");
        }
        return inbox(userId, tenantId);
    }

    @Transactional(readOnly = true)
    public List<MissionNotificationView> dispatcher(UUID userId, UUID tenantId) {
        tenants.requireMembership(tenantId, userId, EmployeeRole.DISPATCHER);
        return inbox(userId, tenantId);
    }

    private List<MissionNotificationView> inbox(UUID userId, UUID tenantId) {
        return notifications.findTop50ByTenantIdAndRecipientUserIdAndChannelOrderByCreatedAtDesc(
                        tenantId, userId, NotificationChannel.IN_APP).stream()
                .map(n -> new MissionNotificationView(n.getId(), n.getTemplateCode(),
                        UUID.fromString(json.readTree(n.getPayload()).get("missionId").asString()), n.getCreatedAt(),
                        json.readTree(n.getPayload()).path("failureReason").asString(null)))
                .toList();
    }
}
