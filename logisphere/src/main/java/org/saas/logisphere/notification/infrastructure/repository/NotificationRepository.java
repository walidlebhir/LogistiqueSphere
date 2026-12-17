package org.saas.logisphere.notification.infrastructure.repository;

import org.saas.logisphere.notification.infrastructure.entity.Notification;
import org.saas.logisphere.notification.infrastructure.entity.NotificationStatus;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    boolean existsByDeduplicationKey(String deduplicationKey);

    List<Notification> findTop100ByStatusOrderByCreatedAtAsc(NotificationStatus status);
}
