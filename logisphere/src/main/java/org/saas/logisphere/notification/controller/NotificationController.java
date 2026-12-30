package org.saas.logisphere.notification.controller;

import org.saas.logisphere.notification.dto.MissionNotificationView;
import org.saas.logisphere.notification.service.NotificationService;
import org.saas.logisphere.shared.web.CurrentUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}")
class NotificationController {
    private final NotificationService service;
    NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping("/dispatch-notifications")
    List<MissionNotificationView> dispatcher(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId) {
        return service.dispatcher(CurrentUser.id(jwt), tenantId);
    }

    @GetMapping("/my-mission-notifications")
    List<MissionNotificationView> mine(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId) {
        return service.mine(CurrentUser.id(jwt), tenantId);
    }
}
