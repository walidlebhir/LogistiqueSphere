package org.saas.logisphere.notification.infrastructure.repository;

import org.saas.logisphere.notification.infrastructure.entity.NotificationPreference;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface NotificationPreferenceRepository extends JpaRepository<NotificationPreference, UUID> {

    List<NotificationPreference> findAllByUserId(UUID userId);
}
