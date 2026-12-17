package org.saas.logisphere.driver.infrastructure.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.driver.dto.DriverAvailability;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Service du chauffeur (spéc. 08 US-DRV-02, RG-DRV-03). */
class DriverTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);

    private static Driver driver(LocalDate licenseExpiry) {
        Driver driver = Driver.enroll(UUID.randomUUID(), UUID.randomUUID());
        driver.updateLicense("B-1", "B", licenseExpiry);
        return driver;
    }

    @Test
    @DisplayName("RG-DRV-03 : permis expiré = début de service impossible")
    void expiredLicenseBlocksShift() {
        Driver driver = driver(TODAY.minusDays(1));
        assertThatThrownBy(() -> driver.startShift(UUID.randomUUID(), TODAY))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode()).isEqualTo("LICENSE_EXPIRED");
        assertThat(driver.getAvailability()).isEqualTo(DriverAvailability.OFF_DUTY);
    }

    @Test
    @DisplayName("US-DRV-02 CA3 : fin de service impossible pendant une mission")
    void cannotEndShiftDuringMission() {
        Driver driver = driver(TODAY.plusYears(2));
        UUID vehicle = UUID.randomUUID();
        driver.startShift(vehicle, TODAY);
        driver.startMission();
        assertThatThrownBy(driver::endShift).isInstanceOf(DomainException.class);

        driver.finishMission();
        driver.endShift();
        assertThat(driver.getAvailability()).isEqualTo(DriverAvailability.OFF_DUTY);
        assertThat(driver.getCurrentVehicleId()).isEqualTo(vehicle);
    }

    @Test
    void missionRequiresDriverOnDuty() {
        Driver driver = driver(TODAY.plusYears(2));
        assertThatThrownBy(driver::startMission)
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode()).isEqualTo("DRIVER_OFF_DUTY");
    }

    @Test
    void habitualVehicleChangesOnlyOffDuty() {
        Driver driver = driver(TODAY.plusYears(2));
        driver.startShift(UUID.randomUUID(), TODAY);
        assertThatThrownBy(() -> driver.assignHabitualVehicle(UUID.randomUUID())).isInstanceOf(ConflictException.class);
    }
}
