package org.saas.logisphere;

import org.junit.jupiter.api.Test;
import org.saas.logisphere.booking.infrastructure.entity.Booking;
import org.saas.logisphere.booking.infrastructure.entity.BookingChannel;
import org.saas.logisphere.booking.infrastructure.entity.BookingStatus;
import org.saas.logisphere.booking.infrastructure.entity.PickupMode;
import org.saas.logisphere.booking.infrastructure.repository.BookingRepository;
import org.saas.logisphere.customer.infrastructure.entity.Address;
import org.saas.logisphere.customer.infrastructure.entity.Customer;
import org.saas.logisphere.customer.infrastructure.repository.AddressRepository;
import org.saas.logisphere.customer.infrastructure.repository.CustomerRepository;
import org.saas.logisphere.dispatch.infrastructure.entity.Mission;
import org.saas.logisphere.dispatch.dto.MissionType;
import org.saas.logisphere.dispatch.infrastructure.repository.MissionRepository;
import org.saas.logisphere.identity.infrastructure.entity.AppUser;
import org.saas.logisphere.identity.infrastructure.repository.AppUserRepository;
import org.saas.logisphere.shared.domain.Money;
import org.saas.logisphere.shipment.infrastructure.entity.Shipment;
import org.saas.logisphere.shipment.infrastructure.entity.ShipmentStatus;
import org.saas.logisphere.shipment.infrastructure.repository.ShipmentRepository;
import org.saas.logisphere.subscription.infrastructure.entity.UsageCounter;
import org.saas.logisphere.subscription.infrastructure.entity.UsageMetric;
import org.saas.logisphere.subscription.infrastructure.repository.UsageCounterRepository;
import org.saas.logisphere.tenant.infrastructure.entity.Tenant;
import org.saas.logisphere.tenant.infrastructure.repository.TenantRepository;
import org.saas.logisphere.tracking.infrastructure.entity.EventSource;
import org.saas.logisphere.tracking.infrastructure.entity.TrackingEvent;
import org.saas.logisphere.tracking.infrastructure.entity.TrackingEventType;
import org.saas.logisphere.tracking.infrastructure.repository.TrackingEventRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.TestPropertySource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Démarre l'application sur un vrai PostgreSQL (même image que docker-compose) : Flyway applique
 * toutes les migrations puis Hibernate valide le mapping ({@code ddl-auto: validate}).
 * Ignoré automatiquement si Docker n'est pas disponible.
 */
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
// Valeurs de test uniquement : en production, JWT_SECRET et INTERNAL_API_KEY viennent de l'environnement.
@TestPropertySource(properties = {
        "logisphere.security.jwt-secret=test-only-jwt-secret-0123456789-abcdefghijklmnop",
        "logisphere.security.internal-api-key=test-only-internal-key-0123456789-abcdefghij"})
class LogisphereApplicationTests {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:17-3.5").asCompatibleSubstituteFor("postgres"));

    @Autowired AppUserRepository users;
    @Autowired TenantRepository tenants;
    @Autowired CustomerRepository customers;
    @Autowired AddressRepository addresses;
    @Autowired BookingRepository bookings;
    @Autowired ShipmentRepository shipments;
    @Autowired MissionRepository missions;
    @Autowired TrackingEventRepository trackingEvents;
    @Autowired UsageCounterRepository usageCounters;
    @Autowired TransactionTemplate tx;

    private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");

    @Test
    void migrationsApplyAndMappingValidates() {
        // Le contexte a démarré : Flyway a appliqué toutes les migrations et Hibernate a validé le mapping.
        // (Le nombre de lignes dépend de l'ordre d'exécution des autres tests de la classe : on ne le fige pas.)
        assertThat(tenants.count()).isGreaterThanOrEqualTo(0);
    }

    @Test
    void bookingAndShipmentRoundTrip() {
        Fixture f = fixture();
        Booking booking = Booking.draft(new Booking.NewBooking(BookingChannel.MARKETPLACE, f.customerId, f.tenantId,
                f.addressId, f.addressId, PickupMode.HOME_PICKUP, null, null, null, "idem-1"), NOW);
        booking.attachQuote(UUID.randomUUID(), Money.of("200.00", "MAD"), "{\"total\":\"200.00\"}", null);
        bookings.save(booking);
        assertThat(bookings.findByCustomerIdAndIdempotencyKey(f.customerId, "idem-1")).isPresent();

        // Deux copies chargées en parallèle : la seconde écriture est refusée (verrou optimiste).
        Booking first = bookings.findById(booking.getId()).orElseThrow();
        Booking stale = bookings.findById(booking.getId()).orElseThrow();
        first.submitWithoutPrepayment();
        first.confirm(NOW);
        bookings.save(first);
        assertThat(bookings.findById(booking.getId())).get().extracting(Booking::getStatus)
                .isEqualTo(BookingStatus.CONFIRMED);
        stale.cancel("doublon", NOW);
        assertThatThrownBy(() -> bookings.save(stale)).isInstanceOf(ObjectOptimisticLockingFailureException.class);

        Shipment shipment = Shipment.create(booking.getId(), f.tenantId, f.addressId, f.addressId, false,
                Money.of("80.00", "MAD"), NOW);
        shipment.addParcel(new BigDecimal("1.200"), null, null, null, "Vêtements", null, false, false);
        shipment.planLeg(f.tenantId, org.saas.logisphere.shared.domain.TransportMode.ROAD, null, null, null, null,
                null, null);
        shipments.save(shipment);
        tx.executeWithoutResult(status -> {
            Shipment loaded = shipments.findById(shipment.getId()).orElseThrow();
            loaded.markReadyForPickup();
        });

        tx.executeWithoutResult(status -> {
            Shipment found = shipments.findByTrackingNumber(shipment.getTrackingNumber()).orElseThrow();
            assertThat(found.getStatus()).isEqualTo(ShipmentStatus.READY_FOR_PICKUP);
            assertThat(found.getParcels()).singleElement().extracting(p -> p.getStatus())
                    .isEqualTo(ShipmentStatus.READY_FOR_PICKUP);
            assertThat(found.getLegs()).hasSize(1);
            assertThat(found.getVersion()).isEqualTo(1L);
        });
    }

    @Test
    void replayedTrackingEventIsRejectedByUniqueKey() {
        Fixture f = fixture();
        Booking booking = bookings.save(Booking.draft(new Booking.NewBooking(BookingChannel.DIRECT, f.customerId,
                f.tenantId, f.addressId, f.addressId, PickupMode.AGENCY_DROPOFF, null, null, null, null), NOW));
        Shipment shipment = shipments.save(Shipment.create(booking.getId(), f.tenantId, null, null, false, null, NOW));
        TrackingEvent.Record scan = new TrackingEvent.Record(shipment.getId(), null, null, null,
                TrackingEventType.SCAN_PICKUP, NOW, null, null, EventSource.DRIVER_APP, "device-1:scan-42", null);

        trackingEvents.saveAndFlush(TrackingEvent.record(scan, NOW));
        assertThat(trackingEvents.existsByIdempotencyKey("device-1:scan-42")).isTrue();
        assertThatThrownBy(() -> trackingEvents.saveAndFlush(TrackingEvent.record(scan, NOW.plusSeconds(5))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void missionIsInvisibleToAnotherTenant() {
        Fixture f = fixture();
        Tenant other = tenants.save(Tenant.provision("ODOO-" + UUID.randomUUID(), "Concurrent", UUID.randomUUID().toString()));
        Mission mission = missions.save(Mission.plan(f.tenantId, MissionType.PICKUP, null, LocalDate.of(2026, 12, 14), NOW));

        assertThat(missions.findByIdAndTenantId(mission.getId(), f.tenantId)).isPresent();
        assertThat(missions.findByIdAndTenantId(mission.getId(), other.getId())).isEmpty();
    }

    @Test
    void quotaConsumptionIsAtomic() {
        Fixture f = fixture();
        UsageCounter counter = usageCounters.saveAndFlush(UsageCounter.open(f.tenantId, UsageMetric.SHIPMENTS,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), 2L));
        assertThat(usageCounters.tryConsume(counter.getId(), 2)).isEqualTo(1);
        assertThat(usageCounters.tryConsume(counter.getId(), 1)).isZero();
    }

    private Fixture fixture() {
        AppUser user = users.save(AppUser.registerWithPassword(UUID.randomUUID() + "@example.test", "$2a$04$testhashtesthashtesthashtesthashtesthashtesthashtestha", "Test", "User", null, "fr"));
        Tenant tenant = Tenant.provision("ODOO-" + UUID.randomUUID(), "Transports Atlas", UUID.randomUUID().toString());
        tenant.activate(NOW);
        tenants.save(tenant);
        Customer customer = customers.save(Customer.individual(user.getId(), false));
        Address address = addresses.save(Address.ofCustomer(customer.getId(), new Address.Details("Maison", "Sara",
                "+212600000000", "12 rue des Fleurs", null, "Casablanca", null, "20000", "MA", null)));
        return new Fixture(tenant.getId(), customer.getId(), address.getId());
    }

    private record Fixture(UUID tenantId, UUID customerId, UUID addressId) {
    }
}
