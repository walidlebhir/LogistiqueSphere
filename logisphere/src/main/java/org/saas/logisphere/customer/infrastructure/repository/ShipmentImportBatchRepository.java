package org.saas.logisphere.customer.infrastructure.repository;

import org.saas.logisphere.customer.infrastructure.entity.ShipmentImportBatch;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/** Lots d'import : toujours lus dans le périmètre de l'organisation de l'appelant. */
public interface ShipmentImportBatchRepository extends JpaRepository<ShipmentImportBatch, UUID> {

    Optional<ShipmentImportBatch> findByOrganizationIdAndId(UUID organizationId, UUID id);

    Page<ShipmentImportBatch> findAllByOrganizationIdOrderByCreatedAtDesc(UUID organizationId, Pageable pageable);
}
