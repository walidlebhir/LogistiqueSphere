package org.saas.logisphere.support.infrastructure.repository;

import org.saas.logisphere.support.infrastructure.entity.SupportTicketReference;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SupportTicketReferenceRepository extends JpaRepository<SupportTicketReference, UUID> {

    List<SupportTicketReference> findAllByOpenedByUserId(UUID userId);

    List<SupportTicketReference> findAllByOpenedByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<SupportTicketReference> findByOdooTicketId(String odooTicketId);
}
