package org.saas.logisphere.shipment.infrastructure.repository;

import org.saas.logisphere.shipment.infrastructure.entity.Shipment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShipmentRepository extends JpaRepository<Shipment, UUID> {

    Optional<Shipment> findByTrackingNumber(String trackingNumber);

    /** Vrai si l'expédition existe et concerne ce transporteur (contrôle d'appartenance au tenant). */
    boolean existsByIdAndTenantId(UUID id, UUID tenantId);

    /** Suivi public du destinataire invité, par jeton non devinable. */
    Optional<Shipment> findByGuestTrackingToken(String guestTrackingToken);

    List<Shipment> findAllByBookingId(UUID bookingId);
}
