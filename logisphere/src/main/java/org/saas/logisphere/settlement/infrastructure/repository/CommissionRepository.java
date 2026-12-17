package org.saas.logisphere.settlement.infrastructure.repository;

import org.saas.logisphere.settlement.infrastructure.entity.Commission;
import org.saas.logisphere.settlement.infrastructure.entity.OdooSyncStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CommissionRepository extends JpaRepository<Commission, UUID> {

    Optional<Commission> findByBookingId(UUID bookingId);

    List<Commission> findAllByOdooSyncStatus(OdooSyncStatus status);
}
