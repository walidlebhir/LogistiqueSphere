package org.saas.logisphere.dispatch.infrastructure.entity;

import org.saas.logisphere.dispatch.dto.AssignmentStatus;
import org.saas.logisphere.dispatch.dto.MissionType;
import org.saas.logisphere.dispatch.dto.MissionStatus;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.shared.domain.DomainException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MissionTest {

    private static final Instant NOW = Instant.parse("2026-12-13T08:00:00Z");

    private Mission mission() {
        return Mission.plan(UUID.randomUUID(), MissionType.DELIVERY, null, LocalDate.of(2026, 12, 13), NOW);
    }

    @Test
    void reassignmentRevokesPreviousAssignment() {
        Mission mission = mission();
        UUID firstDriver = UUID.randomUUID();
        UUID secondDriver = UUID.randomUUID();
        mission.assign(firstDriver, UUID.randomUUID(), null, NOW);
        mission.assign(secondDriver, UUID.randomUUID(), null, NOW.plusSeconds(60));

        assertThat(mission.getAssignments()).hasSize(2);
        assertThat(mission.getAssignments().getFirst().getStatus()).isEqualTo(AssignmentStatus.REVOKED);
        assertThat(mission.activeAssignment()).get().extracting(DriverAssignment::getDriverId).isEqualTo(secondDriver);
    }

    @Test
    void onlyTheAssignedDriverWhoAcceptedCanStart() {
        Mission mission = mission();
        UUID driver = UUID.randomUUID();
        mission.assign(driver, null, null, NOW);
        assertThatThrownBy(() -> mission.start(driver)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> mission.acceptAssignment(UUID.randomUUID())).isInstanceOf(DomainException.class);

        mission.acceptAssignment(driver);
        mission.start(driver);
        assertThat(mission.getStatus()).isEqualTo(MissionStatus.IN_PROGRESS);
    }

    @Test
    void declineReturnsMissionToPlanning() {
        Mission mission = mission();
        UUID driver = UUID.randomUUID();
        mission.assign(driver, null, null, NOW);
        mission.declineAssignment(driver);
        assertThat(mission.getStatus()).isEqualTo(MissionStatus.PLANNED);
        assertThat(mission.activeAssignment()).isEmpty();
    }

    @Test
    void replayedScanKeepsFirstScanTime() {
        Mission mission = mission();
        UUID parcel = UUID.randomUUID();
        mission.addParcel(parcel);
        mission.scanParcel(parcel, NOW);
        mission.scanParcel(parcel, NOW.plusSeconds(300));
        assertThat(mission.getParcels()).singleElement().extracting(MissionParcel::scannedAt).isEqualTo(NOW);
    }

    @Test
    @org.junit.jupiter.api.DisplayName("RG-DSP-01 : une proposition laisse la mission PLANNED, l'acceptation la passe ASSIGNED")
    void missionIsAssignedOnlyWhenTheDriverAccepts() {
        Mission mission = mission();
        UUID driver = UUID.randomUUID();
        mission.assign(driver, UUID.randomUUID(), null, NOW);
        assertThat(mission.getStatus()).isEqualTo(MissionStatus.PLANNED);
        assertThat(mission.activeAssignment()).get().extracting(DriverAssignment::getStatus)
                .isEqualTo(AssignmentStatus.PROPOSED);

        mission.acceptAssignment(driver, NOW.plusSeconds(30));
        mission.acceptAssignment(driver, NOW.plusSeconds(60)); // rejoué : idempotent
        assertThat(mission.getStatus()).isEqualTo(MissionStatus.ASSIGNED);
        assertThat(mission.activeAssignment()).get().extracting(DriverAssignment::getRespondedAt)
                .isEqualTo(NOW.plusSeconds(30));
    }

    @Test
    void acceptedAssignmentCannotBeDeclined() {
        Mission mission = mission();
        UUID driver = UUID.randomUUID();
        mission.assign(driver, null, null, NOW);
        mission.acceptAssignment(driver, NOW);
        assertThatThrownBy(() -> mission.declineAssignment(driver, NOW, "malade")).isInstanceOf(DomainException.class);
    }

    @Test
    @org.junit.jupiter.api.DisplayName("US-DSP-10 : annulation avec motif obligatoire, affectation révoquée")
    void cancelRequiresReasonAndRevokesAssignment() {
        Mission mission = mission();
        mission.assign(UUID.randomUUID(), null, null, NOW);
        assertThatThrownBy(() -> mission.cancel(" ")).isInstanceOf(DomainException.class);

        mission.cancel("Client injoignable");
        assertThat(mission.getStatus()).isEqualTo(MissionStatus.CANCELLED);
        assertThat(mission.getCancelReason()).isEqualTo("Client injoignable");
        assertThat(mission.activeAssignment()).isEmpty();
    }

    @Test
    void startedMissionCannotBeCancelled() {
        Mission mission = mission();
        UUID driver = UUID.randomUUID();
        mission.assign(driver, null, null, NOW);
        mission.acceptAssignment(driver, NOW);
        mission.start(driver);
        assertThatThrownBy(() -> mission.cancel("trop tard"))
                .isInstanceOf(org.saas.logisphere.shared.domain.InvalidStateTransitionException.class);
    }

    @Test
    @org.junit.jupiter.api.DisplayName("RG-DSP-02 : chevauchement des créneaux d'un même jour")
    void overlapUsesTimeWindowsOrWholeDay() {
        Mission morning = mission();
        Mission afternoon = mission();
        Mission noWindow = mission();
        morning.reschedule(morning.getScheduledDate(), 1, NOW, NOW.plusSeconds(3 * 3600));
        afternoon.reschedule(afternoon.getScheduledDate(), 2, NOW.plusSeconds(4 * 3600), NOW.plusSeconds(6 * 3600));

        assertThat(morning.overlaps(afternoon)).isFalse();
        assertThat(morning.overlaps(noWindow)).isTrue();
        Mission tomorrow = Mission.plan(UUID.randomUUID(), MissionType.PICKUP, null, LocalDate.of(2026, 12, 14), NOW);
        assertThat(noWindow.overlaps(tomorrow)).isFalse();
    }

    @Test
    void timeWindowMustBeOrdered() {
        Mission mission = mission();
        assertThatThrownBy(() -> mission.reschedule(mission.getScheduledDate(), null, NOW, NOW.minusSeconds(1)))
                .isInstanceOf(DomainException.class);
    }
}
