package org.saas.logisphere.fleet.infrastructure.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.fleet.dto.VehicleStatus;
import org.saas.logisphere.fleet.dto.VehicleType;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.InvalidStateTransitionException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Règles du véhicule (spéc. 09) : cycle de vie, documents, archivage. */
// unite test vehicule service management
class VehicleTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);

    private static Vehicle van() {
        return Vehicle.register(UUID.randomUUID(), "  12345-a-6 ", VehicleType.VAN, new BigDecimal("1200"),
                new BigDecimal("12.5"), null);
    }

    @Test
    void plateIsNormalizedAndNewVehicleIsAvailable() {
        Vehicle vehicle = van();
        assertThat(vehicle.getPlateNumber()).isEqualTo("12345-A-6");
        assertThat(vehicle.getStatus()).isEqualTo(VehicleStatus.AVAILABLE);
        assertThat(vehicle.isOperationalOn(TODAY)).isTrue();
    }

    @Test
    void capacityMustBePositive() {
        assertThatThrownBy(() -> Vehicle.register(UUID.randomUUID(), "A", VehicleType.VAN, BigDecimal.ZERO,
                BigDecimal.ONE, null)).isInstanceOf(DomainException.class);
    }

    @Test
    @DisplayName("RG-FLT-01 : maintenance ou document expiré = non affectable")
    void maintenanceOrExpiredDocumentIsNotOperational() {
        Vehicle vehicle = van();
        vehicle.updateDocuments(TODAY.minusDays(1), TODAY.plusYears(1));
        assertThat(vehicle.hasExpiredDocumentOn(TODAY)).isTrue();
        assertThat(vehicle.isOperationalOn(TODAY)).isFalse();

        Vehicle other = van();
        other.sendToMaintenance();
        assertThat(other.isOperationalOn(TODAY)).isFalse();
    }

    @Test
    @DisplayName("US-FLT-04 : remise en service refusée tant qu'un document est expiré")
    void returnToServiceRequiresValidDocuments() {
        Vehicle vehicle = van();
        vehicle.sendToMaintenance();
        vehicle.updateDocuments(TODAY.minusDays(3), null);
        assertThatThrownBy(() -> vehicle.returnToService(TODAY))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode()).isEqualTo("VEHICLE_DOCUMENT_EXPIRED");

        vehicle.updateDocuments(TODAY.plusYears(1), null);
        vehicle.returnToService(TODAY);
        assertThat(vehicle.getStatus()).isEqualTo(VehicleStatus.AVAILABLE);
    }

    @Test
    void outOfServiceCannotGoDirectlyInUse() {
        Vehicle vehicle = van();
        vehicle.putOutOfService();
        assertThatThrownBy(vehicle::markInUse).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    @DisplayName("RG-FLT-03 : archivage = hors service, plus aucune modification, idempotent")
    void archiveIsFinal() {
        Vehicle vehicle = van();
        Instant at = Instant.parse("2026-12-15T10:00:00Z");
        vehicle.archive(at);
        vehicle.archive(at.plusSeconds(60));

        assertThat(vehicle.getStatus()).isEqualTo(VehicleStatus.OUT_OF_SERVICE);
        assertThat(vehicle.getArchivedAt()).isEqualTo(at);
        assertThat(vehicle.isOperationalOn(TODAY)).isFalse();
        assertThatThrownBy(vehicle::sendToMaintenance).isInstanceOf(ConflictException.class);
    }

    @Test
    void vehicleInUseCannotBeArchived() {
        Vehicle vehicle = van();
        vehicle.markInUse();
        assertThatThrownBy(() -> vehicle.archive(Instant.now())).isInstanceOf(ConflictException.class);
        vehicle.release();
        assertThat(vehicle.getStatus()).isEqualTo(VehicleStatus.AVAILABLE);
    }
}
