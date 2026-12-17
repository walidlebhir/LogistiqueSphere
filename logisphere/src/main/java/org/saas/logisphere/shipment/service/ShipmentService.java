package org.saas.logisphere.shipment.service;

import org.saas.logisphere.booking.dto.ShipmentPlan;
import org.saas.logisphere.shared.domain.Money;
import org.saas.logisphere.shipment.infrastructure.entity.Shipment;
import org.saas.logisphere.shipment.infrastructure.repository.ShipmentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

/**
 * Expéditions : création à la confirmation d'une réservation (spec 05 US-COM-08 CA3) ; incidents dans
 * {@link IncidentService}.
 */
@Service
@Transactional(readOnly = true)
public class ShipmentService {

    private static final Logger LOG = LoggerFactory.getLogger(ShipmentService.class);

    private final ShipmentRepository shipments;
    private final Clock clock;

    ShipmentService(ShipmentRepository shipments, Clock clock) {
        this.shipments = shipments;
        this.clock = clock;
    }

    /**
     * Crée l'expédition et son colis au numéro de suivi attribué par la réservation. Idempotent (RG-TR-40) : un
     * événement rejoué retrouve l'expédition par son numéro de suivi (unique) et ne crée rien.
     *
     * @return vrai si l'expédition a été créée
     */
    @Transactional
    public boolean createForConfirmedBooking(UUID bookingId, UUID tenantId, ShipmentPlan plan) {
        if (plan == null || plan.trackingNumber() == null) {
            return false;
        }
        if (shipments.findByTrackingNumber(plan.trackingNumber()).isPresent()) {
            return false;
        }
        Money cod = plan.codAmount() == null ? null : new Money(plan.codAmount(), plan.codCurrency());
        Shipment shipment = Shipment.createForBooking(bookingId, tenantId, plan.trackingNumber(),
                plan.senderAddressId(), plan.recipientAddressId(), plan.international(), cod, clock.instant());
        Money declared = plan.declaredValue() == null || plan.currency() == null ? null
                : new Money(plan.declaredValue(), plan.currency());
        shipment.addParcel(plan.weightKg(), plan.lengthCm(), plan.widthCm(), plan.heightCm(), plan.contents(),
                declared, plan.fragile(), false);
        shipments.save(shipment);
        LOG.debug("Expédition {} créée pour la réservation {}", plan.trackingNumber(), bookingId);
        return true;
    }
}
