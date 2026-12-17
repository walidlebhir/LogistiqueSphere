package org.saas.logisphere.customer.infrastructure.repository;

import org.saas.logisphere.customer.infrastructure.entity.ApiKey;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApiKeyRepository extends JpaRepository<ApiKey, UUID> {

    /** Recherche par empreinte SHA-256 : la valeur de la clé n'est jamais stockée. */
    Optional<ApiKey> findByKeyHash(String keyHash);

    Optional<ApiKey> findByOrganizationIdAndId(UUID organizationId, UUID id);

    List<ApiKey> findAllByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);

    /** Compte un appel par UPDATE atomique (pas de perte d'incrément entre requêtes concurrentes, US-B2B-07 CA3). */
    @Modifying
    @Query("update ApiKey k set k.callCount = k.callCount + 1, k.lastUsedAt = :now where k.id = :id")
    int recordCall(@Param("id") UUID id, @Param("now") Instant now);
}
