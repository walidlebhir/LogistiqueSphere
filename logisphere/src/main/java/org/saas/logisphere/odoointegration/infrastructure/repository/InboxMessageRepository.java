package org.saas.logisphere.odoointegration.infrastructure.repository;

import org.saas.logisphere.odoointegration.infrastructure.entity.InboxMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface InboxMessageRepository extends JpaRepository<InboxMessage, UUID> {

    boolean existsBySourceAndMessageId(String source, String messageId);
}
