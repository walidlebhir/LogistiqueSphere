package org.saas.logisphere.shipment.infrastructure.repository;

import org.saas.logisphere.shipment.infrastructure.entity.ProofOfDelivery;
import org.saas.logisphere.shipment.dto.IncidentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProofOfDeliveryRepository extends JpaRepository<ProofOfDelivery, UUID> {

    Optional<ProofOfDelivery> findByShipmentId(UUID shipmentId);
}
