package org.saas.logisphere.analytics.infrastructure.repository;

import org.saas.logisphere.analytics.infrastructure.entity.DailyCarrierMetric;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface DailyCarrierMetricRepository extends JpaRepository<DailyCarrierMetric, UUID> {

    List<DailyCarrierMetric> findAllByTenantIdAndMetricDateBetween(UUID tenantId, LocalDate from, LocalDate to);
}
