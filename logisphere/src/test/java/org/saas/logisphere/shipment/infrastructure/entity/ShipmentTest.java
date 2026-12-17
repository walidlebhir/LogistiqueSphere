package org.saas.logisphere.shipment.infrastructure.entity;

import org.junit.jupiter.api.Test;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.InvalidStateTransitionException;
import org.saas.logisphere.shared.domain.TransportMode;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ShipmentTest {

    private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");
    private final UUID owner = UUID.randomUUID();
    private final UUID partner = UUID.randomUUID();

    private Shipment shipmentWithParcel() {
        Shipment shipment = Shipment.create(UUID.randomUUID(), owner, UUID.randomUUID(), UUID.randomUUID(), true, null, NOW);
        shipment.addParcel(new BigDecimal("2.500"), null, null, null, "Livres", null, false, false);
        return shipment;
    }

    @Test
    void deliveredShipmentCannotRegress() {
        Shipment shipment = shipmentWithParcel();
        shipment.markReadyForPickup();
        shipment.changeStatus(ShipmentStatus.PICKED_UP, NOW);
        shipment.changeStatus(ShipmentStatus.OUT_FOR_DELIVERY, NOW);
        shipment.changeStatus(ShipmentStatus.DELIVERED, NOW);

        assertThatThrownBy(() -> shipment.changeStatus(ShipmentStatus.IN_TRANSIT, NOW))
                .isInstanceOf(InvalidStateTransitionException.class);
        assertThat(shipment.getParcels()).allMatch(p -> p.getStatus() == ShipmentStatus.DELIVERED);
    }

    @Test
    void replayedSameStatusIsIdempotent() {
        Shipment shipment = shipmentWithParcel();
        shipment.markReadyForPickup();
        shipment.changeStatus(ShipmentStatus.READY_FOR_PICKUP, NOW);
        assertThat(shipment.getStatus()).isEqualTo(ShipmentStatus.READY_FOR_PICKUP);
    }

    @Test
    void shipmentWithoutParcelCannotBePickedUp() {
        Shipment shipment = Shipment.create(UUID.randomUUID(), owner, null, null, false, null, NOW);
        assertThatThrownBy(shipment::markReadyForPickup).isInstanceOf(DomainException.class);
    }

    @Test
    void partnerSeesOnlyItsOwnLegs() {
        Shipment shipment = shipmentWithParcel();
        shipment.planLeg(owner, TransportMode.ROAD, null, null, null, null, null, null);
        TransportLeg partnerLeg = shipment.planLeg(partner, TransportMode.AIR, null, null, null, null, null, null);

        assertThat(shipment.isVisibleToTenant(partner)).isTrue();
        assertThat(shipment.legsVisibleTo(partner)).extracting(TransportLeg::getId).containsExactly(partnerLeg.getId());
        assertThat(shipment.legsVisibleTo(owner)).hasSize(2);
        assertThat(shipment.isVisibleToTenant(UUID.randomUUID())).isFalse();
    }

    @Test
    void trackingIdentifiersAreGeneratedAndGuestTokenIsUnguessable() {
        Shipment shipment = shipmentWithParcel();
        assertThat(shipment.getTrackingNumber()).matches("LS\\d{12}");
        assertThat(shipment.getGuestTrackingToken()).hasSize(43);
        assertThat(shipment.getParcels().getFirst().getBarcode()).isEqualTo(shipment.getTrackingNumber() + "-1");
    }
}
