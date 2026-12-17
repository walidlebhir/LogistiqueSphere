package org.saas.logisphere.customs.infrastructure.repository;

import org.saas.logisphere.customs.infrastructure.entity.CustomsDocument;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface CustomsDocumentRepository extends JpaRepository<CustomsDocument, UUID> {

    List<CustomsDocument> findAllByShipmentId(UUID shipmentId);
}
