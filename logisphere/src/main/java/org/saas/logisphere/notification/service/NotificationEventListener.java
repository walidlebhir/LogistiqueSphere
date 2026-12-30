package org.saas.logisphere.notification.service;

import org.saas.logisphere.dispatch.dto.PickupDriverNotification;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
class NotificationEventListener {
    private final NotificationService service;

    NotificationEventListener(NotificationService service) {
        this.service = service;
    }

    @EventListener
    void onDispatcherNotification(org.saas.logisphere.dispatch.dto.PickupDispatcherNotification event) {
        service.recordDispatcher(event);
    }

    @EventListener
    void onPickupNotification(PickupDriverNotification event) {
        service.recordPickup(event);
    }
}
