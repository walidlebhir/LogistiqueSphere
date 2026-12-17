package org.saas.logisphere.pricing.infrastructure.repository;

import org.saas.logisphere.pricing.infrastructure.entity.Quote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface QuoteRepository extends JpaRepository<Quote, UUID> {

    List<Quote> findAllByCustomerId(UUID customerId);

    Optional<Quote> findByTenantIdAndId(UUID tenantId, UUID id);
}
