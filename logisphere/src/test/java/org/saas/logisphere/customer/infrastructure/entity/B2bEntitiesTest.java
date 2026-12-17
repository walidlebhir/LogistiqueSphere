package org.saas.logisphere.customer.infrastructure.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.InvalidStateTransitionException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Règles des entités de l'espace client professionnel. */
class B2bEntitiesTest {

    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");
    private static final UUID ORG = UUID.randomUUID();

    @Test
    @DisplayName("US-B2B-02 CA2 : un membre retiré perd l'accès et peut être réintégré comme MEMBER")
    void memberRemovalAndReinstatement() {
        Customer owner = Customer.businessMember(UUID.randomUUID(), ORG, OrganizationRole.OWNER, false);
        assertThat(owner.isOrganizationOwner()).isTrue();

        owner.removeFromOrganization(NOW);
        assertThat(owner.getMembershipStatus()).isEqualTo(MembershipStatus.REMOVED);
        assertThat(owner.isOrganizationOwner()).isFalse();
        assertThat(owner.isActiveBusinessMember()).isFalse();
        assertThat(owner.getOrganizationId()).isEqualTo(ORG); // ses réservations restent rattachées
        assertThatThrownBy(() -> owner.removeFromOrganization(NOW)).isInstanceOf(InvalidStateTransitionException.class);
        assertThatThrownBy(() -> owner.changeRole(OrganizationRole.OWNER)).isInstanceOf(ConflictException.class);

        owner.reinstate();
        assertThat(owner.isActiveBusinessMember()).isTrue();
        assertThat(owner.getOrgRole()).isEqualTo(OrganizationRole.MEMBER);
        assertThat(owner.getRemovedAt()).isNull();
    }

    @Test
    void individualsHaveNoOrganizationOperations() {
        Customer individual = Customer.individual(UUID.randomUUID(), false);
        assertThat(individual.getMembershipStatus()).isEqualTo(MembershipStatus.ACTIVE);
        assertThatThrownBy(() -> individual.changeRole(OrganizationRole.OWNER)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> individual.removeFromOrganization(NOW)).isInstanceOf(DomainException.class);
    }

    @Test
    void organizationKeepsBusinessType() {
        CustomerOrganization org = CustomerOrganization.create("Atlas Import SARL", "001234567000089", null,
                BusinessType.IMPORT_EXPORT_AGENT);
        assertThat(org.getBusinessType()).isEqualTo(BusinessType.IMPORT_EXPORT_AGENT);
        assertThat(CustomerOrganization.create("PME", "001234567000089", null).getBusinessType())
                .isEqualTo(BusinessType.COMPANY);
    }

    @Test
    @DisplayName("US-B2B-03 : un destinataire du carnet exige nom et téléphone, et s'archive sans être supprimé")
    void recipientRequiresContactAndArchives() {
        var details = new Address.Details(null, "Amina", "0661234567", "12 bd Zerktouni", null, "Casablanca", null,
                "20000", "MA", null);
        Address recipient = Address.recipientOf(ORG, details, "k".repeat(64));
        assertThat(recipient.getDedupKey()).hasSize(64);
        recipient.archive(NOW);
        recipient.archive(NOW.plusSeconds(5));
        assertThat(recipient.getArchivedAt()).isEqualTo(NOW);

        var noPhone = new Address.Details(null, "Amina", null, "12 bd", null, "Casablanca", null, null, "MA", null);
        assertThatThrownBy(() -> Address.recipientOf(ORG, noPhone, "k")).isInstanceOf(DomainException.class);
    }

    @Test
    @DisplayName("Demande d'expédition : READY → CANCELLED ou BOOKED, états finaux")
    void shipmentRequestLifecycle() {
        ShipmentRequest request = request(new BigDecimal("450.00"), CarrierStrategy.CHEAPEST, null);
        assertThat(request.getStatus()).isEqualTo(ShipmentRequestStatus.READY);
        assertThat(request.hasCashOnDelivery()).isTrue();
        assertThat(request.getWeightKg()).isEqualByComparingTo("2.5");

        request.cancel(NOW);
        assertThat(request.getStatus()).isEqualTo(ShipmentRequestStatus.CANCELLED);
        assertThatThrownBy(() -> request.cancel(NOW)).isInstanceOf(InvalidStateTransitionException.class);
        assertThatThrownBy(() -> request.markBooked(UUID.randomUUID()))
                .isInstanceOf(InvalidStateTransitionException.class);

        ShipmentRequest booked = request(null, CarrierStrategy.CHEAPEST, null);
        booked.markBooked(UUID.randomUUID());
        assertThat(booked.getStatus()).isEqualTo(ShipmentRequestStatus.BOOKED);
        assertThatThrownBy(() -> booked.cancel(NOW)).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    @DisplayName("RG-TR-30 : montants positifs à 2 décimales, devise ISO ; transporteur cohérent avec la stratégie")
    void shipmentRequestValidation() {
        assertThatThrownBy(() -> request(new BigDecimal("-1"), CarrierStrategy.CHEAPEST, null))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> request(new BigDecimal("1.234"), CarrierStrategy.CHEAPEST, null))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> request(null, CarrierStrategy.FIXED_CARRIER, null))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> request(null, CarrierStrategy.CHEAPEST, UUID.randomUUID()))
                .isInstanceOf(DomainException.class);
    }

    @Test
    @DisplayName("US-B2B-04 : statut du lot selon les lignes créées, doublons et erreurs")
    void batchStatus() {
        ShipmentImportBatch ok = batch();
        ok.complete(3, 2, 1, 0, "[]");
        assertThat(ok.getStatus()).isEqualTo(ImportBatchStatus.VALIDATED);

        ShipmentImportBatch partial = batch();
        partial.complete(3, 1, 0, 2, "[]");
        assertThat(partial.getStatus()).isEqualTo(ImportBatchStatus.PARTIALLY_VALIDATED);

        ShipmentImportBatch rejected = batch();
        rejected.complete(2, 0, 0, 2, "[]");
        assertThat(rejected.getStatus()).isEqualTo(ImportBatchStatus.REJECTED);

        assertThatThrownBy(() -> batch().complete(3, 1, 1, 0, "[]")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> ShipmentImportBatch.open(ORG, null, ImportSource.CSV, "f.csv",
                CarrierStrategy.FIXED_CARRIER, null)).isInstanceOf(DomainException.class);
    }

    @Test
    @DisplayName("US-B2B-07 / RG-B2B-04 : une clé révoquée ou expirée est inutilisable")
    void apiKeyLifecycle() {
        ApiKey key = ApiKey.issue(ORG, UUID.randomUUID(), "ERP", "lsk_0011aabb", "h".repeat(64),
                "[\"bookings:write\"]", 60, NOW.plusSeconds(3600), NOW);
        assertThat(key.isUsableAt(NOW)).isTrue();
        assertThat(key.statusAt(NOW)).isEqualTo("ACTIVE");
        assertThat(key.isUsableAt(NOW.plusSeconds(3600))).isFalse();
        assertThat(key.statusAt(NOW.plusSeconds(7200))).isEqualTo("EXPIRED");

        key.revoke(NOW);
        assertThat(key.isUsableAt(NOW)).isFalse();
        assertThat(key.statusAt(NOW)).isEqualTo("REVOKED");

        assertThatThrownBy(() -> ApiKey.issue(ORG, UUID.randomUUID(), "x", "p", "h", "[]", 0, null, NOW))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> ApiKey.issue(ORG, UUID.randomUUID(), "x", "p", "h", "[]", 60, NOW.minusSeconds(1), NOW))
                .isInstanceOf(DomainException.class);
    }

    @Test
    @DisplayName("Réservation refusée ou annulée : la demande redevient READY ; un rejeu ou une autre réservation est sans effet")
    void releaseAfterRejectedBooking() {
        ShipmentRequest request = request(null, CarrierStrategy.CHEAPEST, null);
        UUID booking = UUID.randomUUID();
        request.markBooked(booking);
        assertThat(request.release(UUID.randomUUID())).isFalse();
        assertThat(request.getStatus()).isEqualTo(ShipmentRequestStatus.BOOKED);
        assertThat(request.release(booking)).isTrue();
        assertThat(request.getStatus()).isEqualTo(ShipmentRequestStatus.READY);
        assertThat(request.getBookingId()).isNull();
        assertThat(request.release(booking)).isFalse();
        request.markBooked(UUID.randomUUID());
        assertThat(request.getStatus()).isEqualTo(ShipmentRequestStatus.BOOKED);
    }

    private static ShipmentImportBatch batch() {
        return ShipmentImportBatch.open(ORG, UUID.randomUUID(), ImportSource.CSV, "lot.csv", CarrierStrategy.CHEAPEST,
                null);
    }

    private static ShipmentRequest request(BigDecimal cod, CarrierStrategy strategy, UUID carrier) {
        return ShipmentRequest.create(
                new ShipmentRequest.Origin(ORG, ImportSource.CSV, null, UUID.randomUUID(), null, null),
                new ShipmentRequest.Details("CMD-1", "Amina", "0661234567", "12 bd Zerktouni", "Casablanca", "20000",
                        "MA", new BigDecimal("2.5"), null, null, null, "Vêtements", new BigDecimal("450.00"), cod,
                        "MAD", strategy, carrier));
    }
}
