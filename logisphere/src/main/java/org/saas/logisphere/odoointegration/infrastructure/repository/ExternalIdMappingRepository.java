package org.saas.logisphere.odoointegration.infrastructure.repository;

import org.saas.logisphere.odoointegration.infrastructure.entity.ExternalIdMapping;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ExternalIdMappingRepository extends JpaRepository<ExternalIdMapping, UUID> {

    Optional<ExternalIdMapping> findByLocalTypeAndLocalId(String localType, UUID localId);
}
