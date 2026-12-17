package org.saas.logisphere.document.infrastructure.repository;

import org.saas.logisphere.document.infrastructure.entity.DocumentMetadata;
import org.saas.logisphere.document.infrastructure.entity.DocumentOwnerType;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface DocumentMetadataRepository extends JpaRepository<DocumentMetadata, UUID> {

    List<DocumentMetadata> findAllByOwnerTypeAndOwnerId(DocumentOwnerType ownerType, UUID ownerId);
}
