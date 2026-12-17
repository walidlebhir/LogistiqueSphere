package org.saas.logisphere.fleet.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.fleet.dto.VehicleType;
import org.saas.logisphere.fleet.infrastructure.entity.Vehicle;
import org.saas.logisphere.marketplace.dto.FleetCapabilities;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Capacités de flotte publiées sur la marketplace : agrégées, sans détail de véhicule (spec 02 §2). */
class FleetMarketplaceCapabilitiesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 16);
    private final UUID tenant = UUID.randomUUID();

    private Vehicle vehicle(String plate, VehicleType type, String kg, String m3, String equipmentJson) {
        Vehicle v = Vehicle.register(tenant, plate, type, new BigDecimal(kg), new BigDecimal(m3), null);
        v.describe(null, equipmentJson, null);
        v.updateDocuments(TODAY.plusDays(100), TODAY.plusDays(100));
        return v;
    }

    @Test
    @DisplayName("Seuls les véhicules opérationnels comptent ; totaux par type, maxima et équipements")
    void aggregatesOperationalVehicles() {
        Vehicle van1 = vehicle("11-A-1", VehicleType.VAN, "1200", "12.5", "[\"TAIL_LIFT\"]");
        Vehicle van2 = vehicle("22-B-2", VehicleType.VAN, "1500", "16", null);
        Vehicle truck = vehicle("33-C-3", VehicleType.TRUCK, "12000", "45", "[\"REFRIGERATED\"]");
        Vehicle inMaintenance = vehicle("44-D-4", VehicleType.SEMI_TRAILER, "25000", "90", "[\"ADR\"]");
        inMaintenance.sendToMaintenance();
        Vehicle expiredInsurance = vehicle("55-E-5", VehicleType.MOTORBIKE, "30", "0.2", null);
        expiredInsurance.updateDocuments(TODAY.minusDays(1), TODAY.plusDays(10));

        FleetCapabilities caps = FleetMarketplaceCapabilities.aggregate(
                List.of(truck, van1, inMaintenance, van2, expiredInsurance), TODAY);

        assertThat(caps.operationalVehicles()).isEqualTo(3);
        assertThat(caps.categories()).containsExactly(
                new FleetCapabilities.VehicleCategory("VAN", 2, new BigDecimal("1500")),
                new FleetCapabilities.VehicleCategory("TRUCK", 1, new BigDecimal("12000")));
        assertThat(caps.maxPayloadKg()).isEqualByComparingTo("12000");
        assertThat(caps.maxVolumeM3()).isEqualByComparingTo("45");
        assertThat(caps.equipment()).containsExactly("REFRIGERATED", "TAIL_LIFT");
    }

    @Test
    @DisplayName("Aucun véhicule opérationnel : capacités vides")
    void emptyFleet() {
        assertThat(FleetMarketplaceCapabilities.aggregate(List.of(), TODAY)).isEqualTo(FleetCapabilities.empty());
    }
}
