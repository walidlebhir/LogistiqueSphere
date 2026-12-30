package org.saas.logisphere;

import org.junit.jupiter.api.Test;
import org.saas.logisphere.booking.dto.BookingConfirmed;
import org.saas.logisphere.booking.infrastructure.entity.Booking;
import org.saas.logisphere.booking.infrastructure.entity.BookingChannel;
import org.saas.logisphere.booking.infrastructure.entity.BookingStatus;
import org.saas.logisphere.booking.infrastructure.entity.PaymentMode;
import org.saas.logisphere.booking.infrastructure.entity.PickupMode;
import org.saas.logisphere.booking.infrastructure.repository.BookingRepository;
import org.saas.logisphere.carrier.dto.RegisterCarrier;
import org.saas.logisphere.carrier.dto.Address;
import org.saas.logisphere.carrier.dto.NewAgency;
import org.saas.logisphere.carrier.dto.NewCoverageZone;
import org.saas.logisphere.carrier.dto.UpdateProfile;
import org.saas.logisphere.carrier.service.CarrierService;
import org.saas.logisphere.dispatch.dto.MissionType;
import org.saas.logisphere.dispatch.infrastructure.entity.Mission;
import org.saas.logisphere.dispatch.infrastructure.repository.MissionRepository;
import org.saas.logisphere.marketplace.dto.OfferRequest;
import org.saas.logisphere.marketplace.service.OfferService;
import org.saas.logisphere.pricing.dto.RateCardRequest;
import org.saas.logisphere.pricing.dto.Surcharges;
import org.saas.logisphere.pricing.service.RateCardService;
import org.saas.logisphere.shared.domain.Money;
import org.saas.logisphere.shipment.infrastructure.entity.ShipmentStatus;
import org.saas.logisphere.shipment.infrastructure.repository.ShipmentRepository;
import org.saas.logisphere.tenant.dto.EmployeeRole;
import org.saas.logisphere.tenant.dto.InviteEmployee;
import org.saas.logisphere.tenant.service.TenantService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "logisphere.security.jwt-secret=test-only-jwt-secret-0123456789-abcdefghijklmnop",
        "logisphere.security.internal-api-key=test-only-internal-key-0123456789-abcdefghij",
        "logisphere.jobs.enabled=false"})
class PickupPlanningIntegrationTests {
    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:17-3.5").asCompatibleSubstituteFor("postgres"));

    private static final Instant NOW = Instant.parse("2026-12-26T10:00:00Z");
    private static final String QUEUE = "/api/v1/tenants/{tenantId}/pickup-planning";
    private static final String ORG = "/api/v1/customers/me/organization";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    @Autowired MockMvc mvc;
    @Autowired CarrierService carriers;
    @Autowired OfferService offers;
    @Autowired RateCardService rateCards;
    @Autowired TenantService tenants;
    @Autowired BookingRepository bookings;
    @Autowired ShipmentRepository shipments;
    @Autowired MissionRepository missions;
    @Autowired org.saas.logisphere.driver.service.DriverService driverService;
    @Autowired org.saas.logisphere.fleet.service.FleetService fleetService;
    @Autowired ApplicationEventPublisher events;
    @Autowired TransactionTemplate transactions;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired GuestTestClock guestClock;

    @org.springframework.boot.test.context.TestConfiguration
    static class GuestClockConfig {
        @org.springframework.context.annotation.Bean
        @org.springframework.context.annotation.Primary
        GuestTestClock guestTestClock() { return new GuestTestClock(); }
    }
    static final class GuestTestClock extends java.time.Clock {
        private volatile Instant fixed;
        void at(Instant at) { fixed = at; }
        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public java.time.Clock withZone(java.time.ZoneId zone) { return java.time.Clock.fixed(instant(), zone); }
        @Override public Instant instant() { return fixed == null ? Instant.now() : fixed; }
    }


    private static final String ELIGIBLE = """
            {"weightKg":2,"originCity":"Fes","originCountry":"MA","destinationCity":"Rabat",
            "destinationCountry":"MA","offerName":"Standard","serviceType":"STANDARD","insured":false,
            "transportMode":"ROAD","scope":"NATIONAL","deliveryProofMethod":"SIGNATURE"}
            """;

    @Test
    void realBusinessBookingWithAutomaticAcceptancePopulatesPlanningSnapshot() throws Exception {
        var owner = carrier();
        carriers.updateProfile(owner.userId(), owner.tenantId(),
                new UpdateProfile("Pickup", "Transport national", null, "ops@example.test", null, List.of(), null));
        carriers.openAgency(owner.userId(), owner.tenantId(), new NewAgency("Casa", "CASA",
                new Address("Rue A", null, "Casablanca", null, "20000", "MA", null, null), false));
        for (String city : List.of("Casablanca", "Rabat")) {
            carriers.defineCoverageZone(owner.userId(), owner.tenantId(),
                    new NewCoverageZone(city, "MA", null, city, List.of(), false));
        }
        carriers.submitForValidation(owner.userId(), owner.tenantId());
        carriers.publish(owner.tenantId());
        var offer = offers.create(owner.userId(), owner.tenantId(),
                new OfferRequest("Standard domicile", "STANDARD", "ROAD", "NATIONAL", null, null,
                        true, false, false, null, "MAD", 1, 2, "AUTO", 24, null, 2));
        rateCards.create(owner.userId(), owner.tenantId(), offer.id(),
                new RateCardRequest(null, null, BigDecimal.ZERO, null, "MAD", BigDecimal.valueOf(50),
                        BigDecimal.ONE, null, null, Surcharges.none(), LocalDate.now(ZoneOffset.UTC), null));
        offers.submit(owner.userId(), owner.tenantId(), offer.id(),
                offers.get(owner.userId(), owner.tenantId(), offer.id()).version());
        offers.publish(offer.id());

        String registration = """
                {"owner":{"email":"pro-%s@example.test","password":"motdepasse42","firstName":"Nadia","lastName":"Pro","locale":"fr"},
                 "legalName":"Atlas Trading SARL","taxId":"001234567000089","billingEmail":"compta@atlas.test",
                 "billingAddress":{"line1":"45 bd Zerktouni","city":"Casablanca","countryCode":"MA"},
                 "marketingConsent":false,"businessType":"ECOMMERCE"}
                """.formatted(UUID.randomUUID());
        var customer = JSON.readTree(mvc.perform(post("/api/v1/customers/register/business")
                        .contentType("application/json").content(registration))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        UUID customerUser = UUID.fromString(customer.get("userId").asString());
        var request = JSON.readTree(mvc.perform(post(ORG + "/shipment-requests")
                        .with(jwt().jwt(j -> j.subject(customerUser.toString())))
                        .contentType("application/json").content("""
                                {"recipientName":"Client","recipientPhone":"0600000001","addressLine1":"Rue B",
                                 "city":"Rabat","countryCode":"MA","weightKg":2,"contents":"Livres"}
                                """))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String book = """
                {"requestIds":["%s"],"offerId":"%s","pickupMode":"HOME_PICKUP","paymentMode":"ON_ACCOUNT"}
                """.formatted(request.get("id").asString(), offer.id());
        var result = JSON.readTree(mvc.perform(post(ORG + "/bookings")
                        .with(jwt().jwt(j -> j.subject(customerUser.toString())))
                        .contentType("application/json").content(book))
                .andExpect(status().isCreated()).andExpect(jsonPath("$[0].status").value("CONFIRMED"))
                .andReturn().getResponse().getContentAsString());
        mvc.perform(get(QUEUE, owner.tenantId()).with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].trackingNumber").value(result.get(0).get("trackingNumber").asString()))
                .andExpect(jsonPath("$.content[0].offerName").value("Standard domicile"))
                .andExpect(jsonPath("$.content[0].originCity").value("Casablanca"))
                .andExpect(jsonPath("$.content[0].destinationCity").value("Rabat"));

        UUID bookingId = UUID.fromString(result.get(0).get("id").asString());
        assertThat(shipments.findAllByBookingId(bookingId).getFirst().getMaxDeliveryAttempts()).isEqualTo(2);
        String tracking = result.get(0).get("trackingNumber").asString();
        var label = get(ORG + "/bookings/{bookingId}/label", bookingId)
                .with(jwt().jwt(j -> j.subject(customerUser.toString())));
        var outsider = JSON.readTree(mvc.perform(post("/api/v1/customers/register/business")
                        .contentType("application/json").content(registration
                                .replaceFirst("pro-[^@]+@", "pro-" + UUID.randomUUID() + "@")
                                .replace("001234567000089", "001234567000090")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        mvc.perform(get(ORG + "/bookings/{bookingId}/label", bookingId)
                        .with(jwt().jwt(j -> j.subject(outsider.get("userId").asString()))))
                .andExpect(status().isNotFound());
        mvc.perform(get(ORG + "/bookings/{bookingId}/label", bookingId)).andExpect(status().isUnauthorized());
        assertThat(firstPickup(owner).get("status").asString()).isEqualTo("CREATED");
        String historyUrl = "/api/v1/customers/me/bookings/{bookingId}/history";
        var historyToken = jwt().jwt(j -> j.subject(customerUser.toString()));
        mvc.perform(get(historyUrl, bookingId).with(historyToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.trackingNumber").value(tracking))
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andExpect(jsonPath("$.carrierName").value(result.get(0).get("carrierName").asString()))
                .andExpect(jsonPath("$.events").isEmpty())
                .andExpect(jsonPath("$.parcels[0].status").value("CREATED"))
                .andExpect(jsonPath("$.estimatedDeliveryAt").doesNotExist())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));
        mvc.perform(get(historyUrl, bookingId).with(jwt().jwt(j -> j.subject(outsider.get("userId").asString()))))
                .andExpect(status().isNotFound());
        mvc.perform(get(historyUrl, bookingId)).andExpect(status().isUnauthorized());
        String guestUrl = "/api/v1/public/tracking/guest";
        String management = "/api/v1/customers/me/bookings/{bookingId}/guest-tracking";
        mvc.perform(get(guestUrl).with(r -> { r.setRemoteAddr("192.0.2.21"); return r; }))
                .andExpect(status().isNotFound());
        mvc.perform(get(management, bookingId).with(jwt().jwt(j -> j.subject(outsider.get("userId").asString()))))
                .andExpect(status().isNotFound());
        var link = JSON.readTree(mvc.perform(get(management, bookingId).with(historyToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String guestToken = link.get("url").asString().split("#token=", 2)[1];
        assertThat(guestToken.length()).isEqualTo(43);
        mvc.perform(get(guestUrl).header("X-Guest-Tracking-Token", guestToken).with(r -> { r.setRemoteAddr("192.0.2.21"); return r; }))
                .andExpect(status().isOk()).andExpect(jsonPath("$.trackingNumber").value(tracking))
                .andExpect(jsonPath("$.status").value("CREATED")).andExpect(jsonPath("$.parcels").doesNotExist())
                .andExpect(jsonPath("$.deliveryProof").doesNotExist());
        mvc.perform(post(management + "/revoke", bookingId).with(jwt().jwt(j -> j.subject(outsider.get("userId").asString()))))
                .andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("select count(*) from notification.guest_tracking_notice where shipment_id = ?", Long.class,
                shipments.findAllByBookingId(bookingId).getFirst().getId())).isEqualTo(1L);
        UUID noticeShipmentId = shipments.findAllByBookingId(bookingId).getFirst().getId();
        var savedBooking = bookings.findByTenantIdAndId(owner.tenantId(), bookingId).orElseThrow();
        transactions.executeWithoutResult(tx -> events.publishEvent(new BookingConfirmed(bookingId, owner.tenantId(),
                savedBooking.getCustomerId(), savedBooking.getTotalAmount(), savedBooking.getCurrency(), NOW, null)));
        assertThat(jdbc.queryForObject("select count(*) from notification.guest_tracking_notice where shipment_id = ?", Long.class, noticeShipmentId)).isEqualTo(1L);
        mvc.perform(get(guestUrl).header("X-Guest-Tracking-Token", "A".repeat(43)).with(r -> { r.setRemoteAddr("192.0.2.21"); return r; }))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("GUEST_TRACKING_UNAVAILABLE"));

        String listing = "/api/v1/customers/me/bookings";
        mvc.perform(get(listing).with(historyToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.content[0].bookingId").value(bookingId.toString()))
                .andExpect(jsonPath("$.content[0].totalAmount").doesNotExist());
        mvc.perform(get(listing).with(jwt().jwt(j -> j.subject(outsider.get("userId").asString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        var member = JSON.readTree(mvc.perform(post(ORG + "/members").with(historyToken).contentType("application/json")
                .content("{\"email\":\"member-" + UUID.randomUUID() + "@example.test\",\"locale\":\"fr\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        var memberToken = jwt().jwt(j -> j.subject(member.get("userId").asString()));
        mvc.perform(get(historyUrl, bookingId).with(memberToken)).andExpect(status().isOk());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(ORG + "/members/{id}", member.get("customerId").asString())
                .with(historyToken)).andExpect(status().isOk());
        mvc.perform(get(historyUrl, bookingId).with(memberToken)).andExpect(status().isForbidden());
        mvc.perform(get(listing).with(memberToken)).andExpect(status().isForbidden());

        // Simulate a legacy inconsistent identifier: the renderer must fail closed, without making the shipment ready.
        UUID parcelId = UUID.fromString(firstPickup(owner).get("parcelId").asString());
        jdbc.update("update shipment.parcel set barcode = ? where id = ?", "invalid-" + UUID.randomUUID().toString().substring(0, 24), parcelId);
        mvc.perform(label).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("LABEL_UNAVAILABLE"));
        assertThat(firstPickup(owner).get("status").asString()).isEqualTo("CREATED");
        jdbc.update("update shipment.parcel set barcode = ? where id = ?", tracking + "-1", parcelId);

        byte[] firstPdf = mvc.perform(label).andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Content-Type", "application/pdf"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Content-Disposition", "attachment; filename=\"etiquette-" + tracking + ".pdf\""))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(firstPdf, java.nio.charset.StandardCharsets.US_ASCII))
                .startsWith("%PDF-").contains(tracking, tracking + "-1");
        LabelPdfContractAssertions.assertParcelCodes(firstPdf, tracking + "-1");
        byte[] replay = mvc.perform(label).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(replay).isEqualTo(firstPdf);
        transactions.executeWithoutResult(tx -> {
            var shipment = shipments.findAllByBookingId(bookingId).getFirst();
            assertThat(shipment.getStatus()).isEqualTo(ShipmentStatus.READY_FOR_PICKUP);
            assertThat(shipment.getParcels()).hasSize(1);
            assertThat(shipment.getParcels().getFirst().getStatus()).isEqualTo(ShipmentStatus.READY_FOR_PICKUP);
        });
        UUID agencyId = agency(owner, "FES");
        var planned = planPickup(owner, agencyId);
        UUID missionId = UUID.fromString(planned.get("id").asString());
        var resource = availableDriver(owner, agencyId, "CONTACT");
        var another = availableDriver(owner, agencyId, "OTHER");
        propose(owner, planned, resource);
        var token = jwt().jwt(j -> j.subject(resource.userId().toString()));
        String contactUrl = "/api/v1/tenants/{t}/my-missions/{m}/pickup-contact";
        mvc.perform(get(contactUrl, owner.tenantId(), missionId).with(token)).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/tenants/{t}/my-missions/{m}/accept", owner.tenantId(), missionId).with(token))
                .andExpect(status().isOk());
        mvc.perform(get(contactUrl, owner.tenantId(), missionId).with(token)).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/tenants/{t}/my-missions/{m}/start", owner.tenantId(), missionId).with(token))
                .andExpect(status().isOk());
        mvc.perform(get(contactUrl, owner.tenantId(), missionId).with(token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.line1").value("45 bd Zerktouni"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));
        mvc.perform(get(contactUrl, owner.tenantId(), missionId)
                .with(jwt().jwt(j -> j.subject(another.userId().toString())))).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/tenants/{t}/my-missions/{m}/fail", owner.tenantId(), missionId).with(token)
                .contentType("application/json").content("{\"reason\":\"OTHER\"}")).andExpect(status().isOk());
        mvc.perform(get(contactUrl, owner.tenantId(), missionId).with(token)).andExpect(status().isNotFound());

        // Retry after the failed collection, and exercise the real business status/guest recipient path.
        String stateUrl = ORG + "/bookings/{bookingId}/shipment-status";
        var customerToken = jwt().jwt(j -> j.subject(customerUser.toString()));
        mvc.perform(get(stateUrl, bookingId).with(customerToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.shipmentStatus").value("READY_FOR_PICKUP"));
        mvc.perform(get(stateUrl, bookingId).with(jwt().jwt(j -> j.subject(outsider.get("userId").asString()))))
                .andExpect(status().isNotFound());
        var row = firstPickup(owner);
        UUID shipmentId = UUID.fromString(row.get("shipmentId").asString());
        var retry = JSON.readTree(mvc.perform(post(QUEUE + "/{shipmentId}/plan", owner.tenantId(), shipmentId)
                .with(jwt().jwt(j -> j.subject(owner.userId().toString()))).contentType("application/json")
                .content("{\"scheduledDate\":\"2026-12-30\",\"version\":" + row.get("version").asLong() + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        UUID retryId = UUID.fromString(retry.get("id").asString());
        propose(owner, retry, resource);
        String execution = "/api/v1/tenants/{t}/my-missions/{m}/";
        for (String action : List.of("accept", "start")) mvc.perform(post(execution + action, owner.tenantId(), retryId).with(token)).andExpect(status().isOk());
        var collected = new StartedPickup(owner, agencyId, shipmentId, retryId, parcelId,
                UUID.fromString(retry.get("transportLegId").asString()), tracking + "-1", resource);
        confirmCollectedPickup(collected);
        mvc.perform(get(historyUrl, bookingId).with(historyToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PICKED_UP"))
                .andExpect(jsonPath("$.events[0].type").value("FAILED"))
                .andExpect(jsonPath("$.events[1].type").value("SCAN_PICKUP"))
                .andExpect(jsonPath("$.events[1].city").value("Casablanca"))
                .andExpect(jsonPath("$.events[1].occurredAt").isNotEmpty())
                .andExpect(jsonPath("$.events[1].missionId").doesNotExist())
                .andExpect(jsonPath("$.events[1].payload").doesNotExist())
                .andExpect(jsonPath("$.events[1].proofs").doesNotExist())
                .andExpect(jsonPath("$.missions").doesNotExist());
        var delivery = JSON.readTree(mvc.perform(post("/api/v1/tenants/{t}/missions/{m}/plan-delivery", owner.tenantId(), retryId)
                .with(jwt().jwt(j -> j.subject(owner.userId().toString()))).contentType("application/json")
                .content(deliveryPlanBody(missions.findById(retryId).orElseThrow().getVersion())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        UUID deliveryId = UUID.fromString(delivery.get("id").asString());
        for (String action : List.of("accept", "start")) mvc.perform(post(execution + action, owner.tenantId(), deliveryId).with(token)).andExpect(status().isOk());
        mvc.perform(post(execution + "scan-load", owner.tenantId(), deliveryId).with(token).header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType("application/json").content(JSON.createObjectNode().put("barcode", tracking + "-1").put("occurredAt", Instant.now().toString()).toString())).andExpect(status().isOk());
        mvc.perform(post(execution + "depart-delivery", owner.tenantId(), deliveryId).with(token).header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType("application/json").content(JSON.createObjectNode().put("occurredAt", Instant.now().toString()).toString())).andExpect(status().isOk());
        mvc.perform(get(stateUrl, bookingId).with(customerToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.shipmentStatus").value("OUT_FOR_DELIVERY"));
        assertThat(jdbc.queryForObject("select recipient_phone from notification.delivery_notice where shipment_id=? and template_code='OUT_FOR_DELIVERY'", String.class, shipmentId)).isEqualTo("0600000001");
        assertThat(jdbc.queryForObject("select status from notification.delivery_notice where shipment_id=? and template_code='OUT_FOR_DELIVERY'", String.class, shipmentId)).isEqualTo("PENDING");

        // Simulate a confirmed geocoding result on the immutable destination snapshot.
        UUID addressId = bookings.findByTenantIdAndId(owner.tenantId(), bookingId).orElseThrow().getRecipientAddressId();
        jdbc.update("update customer.address set latitude=34.0, longitude=-6.0 where id=?", addressId);
        var signature = new org.springframework.mock.web.MockMultipartFile("file", "signature.png", "image/png", testProofImage());
        var signatureId = JSON.readTree(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(execution + "delivery-signatures", owner.tenantId(), deliveryId)
                .file(signature).with(token)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asString();
        var pod = JSON.createObjectNode().put("barcode", tracking + "-1").put("recipientName", "Client")
                .put("signatureId", signatureId).put("occurredAt", Instant.now().toString()).put("latitude", 34.01).put("longitude", -6.0);
        String podKey = UUID.randomUUID().toString();
        mvc.perform(post(execution + "confirm-delivery", owner.tenantId(), deliveryId).with(token).header("Idempotency-Key", podKey)
                .contentType("application/json").content(pod.toString())).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("DELIVERY_LOCATION_JUSTIFICATION_REQUIRED"));
        pod.put("latitude", 34.001); // About 111 metres: no justification required.
        mvc.perform(post(execution + "confirm-delivery", owner.tenantId(), deliveryId).with(token).header("Idempotency-Key", podKey)
                .contentType("application/json").content(pod.toString())).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select distance_meters from shipment.proof_of_delivery where shipment_id=?", Double.class, shipmentId)).isBetween(110d, 112d);
        assertThat(jdbc.queryForObject("select count(*) from notification.delivery_notice where shipment_id=? and status='PENDING'", Long.class, shipmentId)).isEqualTo(2L);
        mvc.perform(get(stateUrl, bookingId).with(customerToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.shipmentStatus").value("DELIVERED")).andExpect(jsonPath("$.latitude").doesNotExist())
                .andExpect(jsonPath("$.signatureId").doesNotExist());
        mvc.perform(get(execution + "delivery-signatures/{proofId}", owner.tenantId(), deliveryId, signatureId)
                .with(token)).andExpect(status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));
        // GPS is operational-only, even when a late GPS fact is stored. No private payload crosses the read seam.
        UUID gpsId = UUID.randomUUID();
        jdbc.update("""
                insert into tracking.tracking_event (id, shipment_id, event_type, occurred_at, received_at, source, idempotency_key, payload)
                values (?, ?, 'GPS_POSITION', ?, ?, 'SYSTEM', ?, cast(? as jsonb))
                """, gpsId, shipmentId, java.sql.Timestamp.from(Instant.now().minusSeconds(600)), java.sql.Timestamp.from(Instant.now()),
                "gps:" + gpsId, "{\"private\":\"secret\"}");
        UUID lateId = UUID.randomUUID();
        jdbc.update("""
                insert into tracking.tracking_event (id, shipment_id, event_type, occurred_at, received_at, source, idempotency_key, payload)
                values (?, ?, 'EXCEPTION', ?, ?, 'SYSTEM', ?, cast(? as jsonb))
                """, lateId, shipmentId, java.sql.Timestamp.from(Instant.now().minusSeconds(600)), java.sql.Timestamp.from(Instant.now()),
                "late-client:" + lateId, "{\"private\":\"secret\"}");
        mvc.perform(get(historyUrl, bookingId).with(historyToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"))
                .andExpect(jsonPath("$.events.length()").value(6))
                .andExpect(jsonPath("$.events[0].type").value("EXCEPTION"))
                .andExpect(jsonPath("$.events[0].payload").doesNotExist())
                .andExpect(jsonPath("$.events[5].type").value("DELIVERED"))
                .andExpect(jsonPath("$.events[5].city").value("Rabat"))
                .andExpect(jsonPath("$.deliveryProof.method").value("SIGNATURE"))
                .andExpect(jsonPath("$.deliveryProof.deliveredAt").isNotEmpty())
                .andExpect(jsonPath("$.deliveryProof.signatureId").doesNotExist())
                .andExpect(jsonPath("$.deliveryProof.recipientName").doesNotExist());
        mvc.perform(get(guestUrl).header("X-Guest-Tracking-Token", guestToken).with(r -> { r.setRemoteAddr("192.0.2.21"); return r; }))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DELIVERED"))
                .andExpect(jsonPath("$.events.length()").value(6)).andExpect(jsonPath("$.deliveryProof.method").value("SIGNATURE"))
                .andExpect(jsonPath("$.deliveryProof.signatureId").doesNotExist()).andExpect(jsonPath("$.deliveryProof.recipientName").doesNotExist())
                .andExpect(jsonPath("$.events[0].payload").doesNotExist()).andExpect(jsonPath("$.parcels").doesNotExist());
        Instant deliveredAt = shipments.findAllByBookingId(bookingId).getFirst().getTrackingFinalAt();
        Instant expiresAt = deliveredAt.plus(30, java.time.temporal.ChronoUnit.DAYS);
        try {
            guestClock.at(expiresAt.minusNanos(1));
            mvc.perform(get(guestUrl).header("X-Guest-Tracking-Token", guestToken).with(r -> { r.setRemoteAddr("192.0.2.22"); return r; }))
                    .andExpect(status().isOk());
            guestClock.at(expiresAt);
            mvc.perform(get(guestUrl).header("X-Guest-Tracking-Token", guestToken).with(r -> { r.setRemoteAddr("192.0.2.22"); return r; }))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.events").doesNotExist());
            mvc.perform(get(management, bookingId).with(historyToken)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.active").value(false)).andExpect(jsonPath("$.url").doesNotExist());
        } finally { guestClock.at(null); }
        mvc.perform(post(management + "/revoke", bookingId).with(historyToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.revoked").value(true)).andExpect(jsonPath("$.url").doesNotExist());
        mvc.perform(post(management + "/revoke", bookingId).with(historyToken)).andExpect(status().isOk());
        mvc.perform(get(guestUrl).header("X-Guest-Tracking-Token", guestToken).with(r -> { r.setRemoteAddr("192.0.2.21"); return r; }))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.trackingNumber").doesNotExist());
        mvc.perform(get(execution + "delivery-signatures/{proofId}", owner.tenantId(), deliveryId, signatureId)
                .with(historyToken)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/public/tracking").param("trackingNumber", tracking).with(r -> { r.setRemoteAddr("192.0.2.14"); return r; }))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DELIVERED"))
                .andExpect(jsonPath("$.lastCity").value("Rabat")).andExpect(jsonPath("$.deliveryProof").doesNotExist());
    }

    @Test
    void pickupPlanningCreatesOneLinkedMissionAndReusesSegmentAfterCancellation() throws Exception {
        var owner = carrier();
        var booking = confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        var row = firstPickup(owner);
        UUID shipmentId = UUID.fromString(row.get("shipmentId").asString());
        UUID parcelId = UUID.fromString(row.get("parcelId").asString());
        UUID agency = agency(owner, "FES");
        UUID scoped = employee(owner, EmployeeRole.DISPATCHER, agency);
        UUID outside = employee(owner, EmployeeRole.DISPATCHER, agency(owner, "RABAT"));
        String initial = "{\"scheduledDate\":\"2026-12-30\",\"version\":" + row.get("version").asLong() + "}";
        String path = QUEUE + "/{shipmentId}/plan";
        mvc.perform(post(path, owner.tenantId(), shipmentId).with(jwt().jwt(j -> j.subject(owner.userId().toString())))
                .contentType("application/json").content(initial)).andExpect(status().isConflict());
        mvc.perform(post(QUEUE + "/{shipmentId}/assign-agency", owner.tenantId(), shipmentId)
                .with(jwt().jwt(j -> j.subject(owner.userId().toString()))).contentType("application/json")
                .content(assignmentPayload(agency, row.get("version").asLong()))).andExpect(status().isOk());
        String body = "{\"scheduledDate\":\"2026-12-30\",\"windowStart\":\"2026-12-30T09:00:00Z\","
                + "\"windowEnd\":\"2026-12-30T11:00:00Z\",\"version\":" + firstPickup(owner).get("version").asLong() + "}";
        mvc.perform(post(path, owner.tenantId(), shipmentId).with(jwt().jwt(j -> j.subject(outside.toString())))
                .contentType("application/json").content(body)).andExpect(status().isNotFound());
        var other = carrier();
        mvc.perform(post(path, other.tenantId(), shipmentId).with(jwt().jwt(j -> j.subject(other.userId().toString())))
                .contentType("application/json").content(body)).andExpect(status().isNotFound());
        mvc.perform(post(path, owner.tenantId(), shipmentId).with(jwt().jwt(j -> j.subject(scoped.toString())))
                .contentType("application/json").content(body.replace("2026-12-30T11:00:00Z", "2026-12-30T08:00:00Z")))
                .andExpect(status().isBadRequest());
        var planned = JSON.readTree(mvc.perform(post(path, owner.tenantId(), shipmentId)
                        .with(jwt().jwt(j -> j.subject(scoped.toString()))).contentType("application/json").content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.type").value("PICKUP"))
                .andExpect(jsonPath("$.status").value("PLANNED")).andExpect(jsonPath("$.parcelCount").value(1))
                .andExpect(jsonPath("$.agencyId").value(agency.toString()))
                .andReturn().getResponse().getContentAsString());
        UUID missionId = UUID.fromString(planned.get("id").asString());
        UUID legId = UUID.fromString(planned.get("transportLegId").asString());
        transactions.executeWithoutResult(tx -> {
            var shipment = shipments.findAllByBookingId(booking.getId()).getFirst();
            assertThat(shipment.getLegs()).hasSize(1);
            var leg = shipment.getLegs().getFirst();
            assertThat(leg.getId()).isEqualTo(legId);
            assertThat(leg.getOperatorTenantId()).isEqualTo(owner.tenantId());
            assertThat(leg.getFromAddressId()).isEqualTo(shipment.getOriginAddressId());
            assertThat(leg.getToAddressId()).isEqualTo(shipment.getDestinationAddressId());
            assertThat(missions.findById(missionId).orElseThrow().getParcels())
                    .anyMatch(p -> p.parcelId().equals(parcelId));
        });
        mvc.perform(get(QUEUE, owner.tenantId()).with(jwt().jwt(j -> j.subject(scoped.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(post(path, owner.tenantId(), shipmentId).with(jwt().jwt(j -> j.subject(scoped.toString())))
                .contentType("application/json").content(body)).andExpect(status().isConflict());
        transactions.executeWithoutResult(tx -> missions.findById(missionId).orElseThrow().cancel("REPLAN"));
        String version = firstPickup(owner).get("version").asString();
        mvc.perform(post(path, owner.tenantId(), shipmentId).with(jwt().jwt(j -> j.subject(scoped.toString())))
                .contentType("application/json").content("{\"scheduledDate\":\"2026-12-31\",\"version\":" + version + "}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.transportLegId").value(legId.toString()));
    }

    @Test
    void concurrentPlanningOnReusedSegmentCreatesOnlyOneActivePickup() throws Exception {
        var owner = carrier();
        var booking = confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        var row = firstPickup(owner);
        UUID shipmentId = UUID.fromString(row.get("shipmentId").asString());
        UUID parcelId = UUID.fromString(row.get("parcelId").asString());
        UUID agency = agency(owner, "FES");
        mvc.perform(post(QUEUE + "/{shipmentId}/assign-agency", owner.tenantId(), shipmentId)
                .with(jwt().jwt(j -> j.subject(owner.userId().toString()))).contentType("application/json")
                .content(assignmentPayload(agency, row.get("version").asLong()))).andExpect(status().isOk());
        String path = QUEUE + "/{shipmentId}/plan";
        String body = "{\"scheduledDate\":\"2026-12-30\",\"version\":" + firstPickup(owner).get("version").asLong() + "}";
        var first = JSON.readTree(mvc.perform(post(path, owner.tenantId(), shipmentId)
                .with(jwt().jwt(j -> j.subject(owner.userId().toString()))).contentType("application/json").content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        UUID initialId = UUID.fromString(first.get("id").asString());
        transactions.executeWithoutResult(tx -> missions.findById(initialId).orElseThrow().cancel("REPLAN"));
        String retry = "{\"scheduledDate\":\"2026-12-31\",\"version\":" + firstPickup(owner).get("version").asLong() + "}";
        var ready = new java.util.concurrent.CountDownLatch(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.Callable<Integer> call = () -> {
            ready.countDown();
            if (!start.await(10, java.util.concurrent.TimeUnit.SECONDS)) throw new IllegalStateException("Start timeout");
            return mvc.perform(post(path, owner.tenantId(), shipmentId)
                            .with(jwt().jwt(j -> j.subject(owner.userId().toString())))
                            .contentType("application/json").content(retry))
                    .andReturn().getResponse().getStatus();
        };
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var a = executor.submit(call);
            var b = executor.submit(call);
            assertThat(ready.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(List.of(a.get(20, java.util.concurrent.TimeUnit.SECONDS), b.get(20, java.util.concurrent.TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        }
        assertThat(missions.activePickupParcelIds(owner.tenantId())).containsExactly(parcelId);
        transactions.executeWithoutResult(tx -> {
            var shipment = shipments.findAllByBookingId(booking.getId()).getFirst();
            assertThat(shipment.getLegs()).hasSize(1);
            assertThat(shipment.getLegs().getFirst().getId().toString()).isEqualTo(first.get("transportLegId").asString());
            // Force physical collection through the domain state machine; no further planning is possible.
            shipment.markReadyForPickup();
            shipment.changeStatus(ShipmentStatus.PICKED_UP, NOW);
        });
        mvc.perform(post(path, owner.tenantId(), shipmentId)
                .with(jwt().jwt(j -> j.subject(owner.userId().toString()))).contentType("application/json").content(retry))
                .andExpect(status().isConflict());
        mvc.perform(get(QUEUE, owner.tenantId()).with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void confirmedHomePickupAppearsWithItsSingleParcel() throws Exception {
        var carrier = carrier();
        var booking = pending(carrier.tenantId(), PickupMode.HOME_PICKUP, ELIGIBLE, null);
        mvc.perform(post("/api/v1/tenants/{tenantId}/bookings/{bookingId}/accept", carrier.tenantId(), booking.getId())
                        .with(jwt().jwt(j -> j.subject(carrier.userId().toString()))))
                .andExpect(status().isOk());
        mvc.perform(get(QUEUE, carrier.tenantId()).with(jwt().jwt(j -> j.subject(carrier.userId().toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].trackingNumber").isNotEmpty())
                .andExpect(jsonPath("$.content[0].parcelId").isNotEmpty())
                .andExpect(jsonPath("$.content[0].status").value("CREATED"))
                .andExpect(jsonPath("$.content[0].originCity").value("Fes"))
                .andExpect(jsonPath("$.content[0].agencyId").doesNotExist());
    }

    @Test
    void bookingConfirmedReplayKeepsTheSameShipmentAndParcel() throws Exception {
        var owner = carrier();
        Booking booking = confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        String first = mvc.perform(get(QUEUE, owner.tenantId())
                        .with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andReturn().getResponse().getContentAsString();

        // RG-TR-40 : rejouer le fait métier dans une nouvelle transaction.
        transactions.executeWithoutResult(ignored -> events.publishEvent(new BookingConfirmed(booking.getId(),
                owner.tenantId(), booking.getCustomerId(), booking.getTotalAmount(), booking.getCurrency(), NOW, null)));

        String replayed = mvc.perform(get(QUEUE, owner.tenantId())
                        .with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].barcode").value(booking.getTrackingNumber() + "-1"))
                .andReturn().getResponse().getContentAsString();
        assertThat(replayed).isEqualTo(first);
        assertThat(shipments.findAllByBookingId(booking.getId())).hasSize(1);
    }

    @Test
    void firstReplayRepairsMissingShipmentAndSecondReplayIsIdempotent() throws Exception {
        var owner = carrier();
        Booking booking = pending(owner.tenantId(), PickupMode.HOME_PICKUP, ELIGIBLE, null);
        transactions.executeWithoutResult(ignored -> bookings.findByTenantIdAndId(owner.tenantId(), booking.getId())
                .orElseThrow().confirm(NOW, Booking.newTrackingNumber()));
        var confirmed = bookings.findByTenantIdAndId(owner.tenantId(), booking.getId()).orElseThrow();
        var event = new BookingConfirmed(confirmed.getId(), owner.tenantId(), confirmed.getCustomerId(),
                confirmed.getTotalAmount(), confirmed.getCurrency(), NOW, null);
        assertThat(shipments.findAllByBookingId(booking.getId())).isEmpty();
        for (int i = 0; i < 2; i++) {
            transactions.executeWithoutResult(ignored -> events.publishEvent(event));
        }
        mvc.perform(get(QUEUE, owner.tenantId()).with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].trackingNumber").value(confirmed.getTrackingNumber()));
        Integer parcelCount = transactions.execute(ignored -> shipments.findAllByBookingId(booking.getId()).stream()
                .mapToInt(s -> s.getParcels().size()).sum());
        assertThat(parcelCount).isEqualTo(1);
    }

    @Test
    void shipmentCreationFailureRollsBackBookingConfirmation() throws Exception {
        var owner = carrier();
        var booking = pending(owner.tenantId(), PickupMode.HOME_PICKUP, ELIGIBLE.replace("\"weightKg\":2", "\"weightKg\":-2"), null);
        mvc.perform(post("/api/v1/tenants/{tenantId}/bookings/{bookingId}/accept", owner.tenantId(), booking.getId())
                        .with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isUnprocessableEntity());
        assertThat(bookings.findByTenantIdAndId(owner.tenantId(), booking.getId()).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.PENDING_ACCEPTANCE);
        assertThat(shipments.findAllByBookingId(booking.getId())).isEmpty();
    }

    @Test
    void excludesNonConfirmedDropoffCodOtpInternationalAndIncompleteBookings() throws Exception {
        var owner = carrier();
        pending(owner.tenantId(), PickupMode.HOME_PICKUP, ELIGIBLE, null);
        confirmed(owner, PickupMode.AGENCY_DROPOFF, ELIGIBLE, null);
        confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, Money.of("50.00", "MAD"));
        confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE.replace("SIGNATURE", "OTP"), null);
        confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE.replace("NATIONAL", "INTERNATIONAL"), null);
        confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE.replace("ROAD", "AIR"), null);
        confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE.replace("STANDARD", "FREIGHT"), null);
        confirmed(owner, PickupMode.HOME_PICKUP, "{\"weightKg\":2,\"insured\":false}", null);
        Booking eligible = confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        mvc.perform(get(QUEUE, owner.tenantId()).with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].trackingNumber").value(eligible.getTrackingNumber()));
    }

    @Test
    void activePickupExcludesOnlyItsParcelAndCancellationReleasesIt() throws Exception {
        var owner = carrier();
        Booking booking = confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        UUID parcelId = transactions.execute(ignored -> {
            var shipment = shipments.findAllByBookingId(booking.getId()).getFirst();
            shipment.markReadyForPickup();
            return shipment.getParcels().getFirst().getId();
        });
        // Une mission autonome ne remplace pas la collecte.
        missions.saveAndFlush(Mission.plan(owner.tenantId(), MissionType.PICKUP, null,
                LocalDate.ofInstant(NOW, ZoneOffset.UTC), NOW));
        mvc.perform(get(QUEUE, owner.tenantId()).with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].status").value("READY_FOR_PICKUP"));
        var linked = planPickup(owner, agency(owner, "FES"));
        UUID linkedId = UUID.fromString(linked.get("id").asString());
        mvc.perform(get(QUEUE, owner.tenantId()).with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(post("/api/v1/tenants/{t}/missions/{m}/cancel", owner.tenantId(), linkedId)
                        .with(jwt().jwt(j -> j.subject(owner.userId().toString())))
                        .contentType("application/json").content("{\"reason\":\"Replanifier\"}"))
                .andExpect(status().isOk());
        mvc.perform(get(QUEUE, owner.tenantId()).with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        transactions.executeWithoutResult(ignored -> shipments.findAllByBookingId(booking.getId()).getFirst()
                .changeStatus(ShipmentStatus.PICKED_UP, NOW));
        mvc.perform(get(QUEUE, owner.tenantId()).with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void cancelledShipmentDoesNotAppear() throws Exception {
        var owner = carrier();
        var booking = confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        transactions.executeWithoutResult(ignored -> shipments.findAllByBookingId(booking.getId()).getFirst()
                .changeStatus(ShipmentStatus.CANCELLED, NOW));
        mvc.perform(get(QUEUE, owner.tenantId()).with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void filtersByPlanningStatusBeforePagination() throws Exception {
        var owner = carrier();
        var created = confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        var ready = confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        transactions.executeWithoutResult(ignored -> shipments.findAllByBookingId(ready.getId()).getFirst()
                .markReadyForPickup());
        mvc.perform(get(QUEUE, owner.tenantId()).param("status", "READY_FOR_PICKUP").param("size", "1")
                        .with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].trackingNumber").value(ready.getTrackingNumber()));
        mvc.perform(get(QUEUE, owner.tenantId()).param("status", "CREATED")
                        .with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].trackingNumber").value(created.getTrackingNumber()));
    }

    @Test
    void combinesDateZoneOfferAndStatusFiltersBeforePagination() throws Exception {
        var owner = carrier();
        var wanted = confirmed(owner, PickupMode.HOME_PICKUP,
                ELIGIBLE.replace("Standard", "Standard matin"), null, Instant.parse("2027-01-04T23:30:00Z"));
        confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE.replace("Fes", "Meknes"), null,
                Instant.parse("2027-01-04T23:30:00Z"));
        confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE.replace("Standard", "Economique"), null,
                Instant.parse("2027-01-05T12:00:00Z"));
        confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null, Instant.parse("2027-01-06T12:00:00Z"));
        confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        var auth = jwt().jwt(j -> j.subject(owner.userId().toString()));
        mvc.perform(get(QUEUE, owner.tenantId()).param("from", "2027-01-05").param("to", "2027-01-05").with(auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3));
        mvc.perform(get(QUEUE, owner.tenantId()).param("zone", "fES").with(auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(4));
        mvc.perform(get(QUEUE, owner.tenantId()).param("offer", "matin").with(auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get(QUEUE, owner.tenantId()).param("from", "2027-01-05").param("to", "2027-01-05")
                        .param("zone", "fes").param("offer", "standard").param("status", "CREATED")
                        .param("size", "1").with(auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].trackingNumber").value(wanted.getTrackingNumber()));
        mvc.perform(get(QUEUE, owner.tenantId()).param("offer", "%").with(auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void agencyFiltersUsePersistedAssignmentAndNeverBroadenScope() throws Exception {
        var owner = carrier();
        var other = carrier();
        UUID agency = agency(owner, "FES");
        UUID sameTenantOtherAgency = agency(owner, "RABAT");
        UUID foreignAgency = agency(other, "CASA");
        var first = confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        var second = confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        confirmed(other, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        var admin = jwt().jwt(j -> j.subject(owner.userId().toString()));
        UUID scoped = employee(owner, EmployeeRole.DISPATCHER, agency);
        var dispatcher = jwt().jwt(j -> j.subject(scoped.toString()));
        mvc.perform(get(QUEUE, owner.tenantId()).param("unassigned", "true").with(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get(QUEUE, owner.tenantId()).param("agencyId", agency.toString()).with(dispatcher))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));

        // Rattachement via le contrat public (ticket 03).
        var shipment = shipments.findAllByBookingId(first.getId()).getFirst();
        mvc.perform(post(QUEUE + "/{shipmentId}/assign-agency", owner.tenantId(), shipment.getId())
                        .with(admin).contentType("application/json")
                        .content(assignmentPayload(agency, shipment.getVersion())))
                .andExpect(status().isOk());
        mvc.perform(get(QUEUE, owner.tenantId()).param("agencyId", agency.toString()).with(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].trackingNumber").value(first.getTrackingNumber()));
        mvc.perform(get(QUEUE, owner.tenantId()).param("unassigned", "true").with(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].trackingNumber").value(second.getTrackingNumber()));
        mvc.perform(get(QUEUE, owner.tenantId()).param("agencyId", agency.toString()).with(dispatcher))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get(QUEUE, owner.tenantId()).param("unassigned", "true").with(dispatcher))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        for (UUID forbidden : List.of(foreignAgency, UUID.randomUUID())) {
            mvc.perform(get(QUEUE, owner.tenantId()).param("agencyId", forbidden.toString()).with(admin))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        }
        mvc.perform(get(QUEUE, owner.tenantId()).param("agencyId", sameTenantOtherAgency.toString()).with(dispatcher))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void invalidFiltersAreRejectedWithStableProblemCodes() throws Exception {
        var owner = carrier();
        var auth = jwt().jwt(j -> j.subject(owner.userId().toString()));
        mvc.perform(get(QUEUE, owner.tenantId()).param("status", "CANCELLED").with(auth))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(get(QUEUE, owner.tenantId()).param("from", "not-a-date").with(auth))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(get(QUEUE, owner.tenantId()).param("from", "2027-01-05").param("to", "2027-01-04").with(auth))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(get(QUEUE, owner.tenantId()).param("agencyId", UUID.randomUUID().toString()).param("unassigned", "true").with(auth))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(get(QUEUE, owner.tenantId()).param("zone", "a".repeat(201)).with(auth))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void globalDispatcherAssignsAgencyAndOnlyItsDispatchersCanSeeTheShipment() throws Exception {
        var owner = carrier();
        UUID fes = agency(owner, "FES");
        UUID rabat = agency(owner, "RABAT");
        UUID global = employee(owner, EmployeeRole.DISPATCHER, null);
        UUID local = employee(owner, EmployeeRole.DISPATCHER, fes);
        UUID otherLocal = employee(owner, EmployeeRole.DISPATCHER, rabat);
        var booked = confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        var row = JSON.readTree(mvc.perform(get(QUEUE, owner.tenantId()).with(jwt().jwt(j -> j.subject(global.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].version").isNumber())
                .andReturn().getResponse().getContentAsString()).get("content").get(0);
        UUID shipment = UUID.fromString(row.get("shipmentId").asString());
        long version = row.get("version").asLong();
        mvc.perform(get(QUEUE, owner.tenantId()).with(jwt().jwt(j -> j.subject(local.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(post(QUEUE + "/{shipmentId}/assign-agency", owner.tenantId(), shipment)
                        .with(jwt().jwt(j -> j.subject(global.toString()))).contentType("application/json")
                        .content("{\"agencyId\":\"%s\",\"version\":%d}".formatted(fes, version)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.agencyId").value(fes.toString()))
                .andExpect(jsonPath("$.shipmentId").value(shipment.toString()))
                .andExpect(jsonPath("$.version").value(version + 1));
        mvc.perform(get(QUEUE, owner.tenantId()).with(jwt().jwt(j -> j.subject(local.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].trackingNumber").value(booked.getTrackingNumber()))
                .andExpect(jsonPath("$.content[0].agencyId").value(fes.toString()));
        mvc.perform(get(QUEUE, owner.tenantId()).with(jwt().jwt(j -> j.subject(otherLocal.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get(QUEUE, owner.tenantId()).param("unassigned", "true")
                        .with(jwt().jwt(j -> j.subject(global.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/tenants/{tenantId}/audit-events", owner.tenantId())
                        .param("action", "SHIPMENT_AGENCY_ASSIGNED").with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].actorUserId").value(global.toString()))
                .andExpect(jsonPath("$.content[0].entityId").value(shipment.toString()));
    }
    @Test
    void agencyAssignmentRejectsInvalidScopeAgencyAndStaleVersionWithoutAudit() throws Exception {
        var owner = carrier();
        var foreign = carrier();
        UUID valid = agency(owner, "FES");
        UUID closed = agency(owner, "CLOSED");
        UUID foreignAgency = agency(foreign, "CASA");
        carriers.closeAgency(owner.userId(), owner.tenantId(), closed);
        UUID scoped = employee(owner, EmployeeRole.DISPATCHER, valid);
        UUID driver = employee(owner, EmployeeRole.DRIVER, null);
        confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        confirmed(foreign, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        var row = firstPickup(owner);
        var otherRow = firstPickup(foreign);
        String shipmentId = row.get("shipmentId").asString();
        long version = row.get("version").asLong();
        String path = QUEUE + "/{shipmentId}/assign-agency";
        String payload = assignmentPayload(valid, version);
        mvc.perform(post(path, owner.tenantId(), shipmentId).contentType("application/json").content(payload))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(path, owner.tenantId(), shipmentId).with(jwt().jwt(j -> j.subject(driver.toString())))
                        .contentType("application/json").content(payload)).andExpect(status().isForbidden());
        mvc.perform(post(path, owner.tenantId(), shipmentId).with(jwt().jwt(j -> j.subject(scoped.toString())))
                        .contentType("application/json").content(payload)).andExpect(status().isNotFound());
        var admin = jwt().jwt(j -> j.subject(owner.userId().toString()));
        mvc.perform(post(path, foreign.tenantId(), otherRow.get("shipmentId").asString()).with(admin)
                        .contentType("application/json").content(payload)).andExpect(status().isNotFound());
        mvc.perform(post(path, owner.tenantId(), otherRow.get("shipmentId").asString()).with(admin)
                        .contentType("application/json").content(payload)).andExpect(status().isNotFound());
        for (UUID rejected : List.of(closed, foreignAgency, UUID.randomUUID())) {
            mvc.perform(post(path, owner.tenantId(), shipmentId).with(admin).contentType("application/json")
                            .content(assignmentPayload(rejected, version)))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        }
        mvc.perform(post(path, owner.tenantId(), shipmentId).with(admin).contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(path, owner.tenantId(), shipmentId).with(admin).contentType("application/json")
                        .content(assignmentPayload(valid, version + 1)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STALE_VERSION"));
        mvc.perform(get(QUEUE, owner.tenantId()).param("unassigned", "true").with(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/v1/tenants/{tenantId}/audit-events", owner.tenantId()).param("action", "SHIPMENT_AGENCY_ASSIGNED").with(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));

        mvc.perform(post(path, owner.tenantId(), shipmentId).with(admin).contentType("application/json").content(payload))
                .andExpect(status().isOk());
        mvc.perform(post(path, owner.tenantId(), shipmentId).with(admin).contentType("application/json").content(payload))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STALE_VERSION"));
        mvc.perform(post(path, owner.tenantId(), shipmentId).with(admin).contentType("application/json")
                        .content(assignmentPayload(valid, version + 1)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PICKUP_NOT_ASSIGNABLE"));
    }

    @Test
    void concurrentManualAgencyAssignmentsHaveOneWinnerAndOneAuditEvent() throws Exception {
        var owner = carrier();
        UUID fes = agency(owner, "FES");
        UUID rabat = agency(owner, "RABAT");
        confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        var row = firstPickup(owner);
        String shipmentId = row.get("shipmentId").asString();
        long version = row.get("version").asLong();
        var ready = new java.util.concurrent.CountDownLatch(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            java.util.function.Function<UUID, java.util.concurrent.Callable<Integer>> assign = agency -> () -> {
                ready.countDown();
                if (!start.await(10, java.util.concurrent.TimeUnit.SECONDS)) throw new IllegalStateException("Start timeout");
                return mvc.perform(post(QUEUE + "/{shipmentId}/assign-agency", owner.tenantId(), shipmentId)
                                .with(jwt().jwt(j -> j.subject(owner.userId().toString())))
                                .contentType("application/json").content(assignmentPayload(agency, version)))
                        .andReturn().getResponse().getStatus();
            };
            var a = executor.submit(assign.apply(fes));
            var b = executor.submit(assign.apply(rabat));
            assertThat(ready.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(List.of(a.get(15, java.util.concurrent.TimeUnit.SECONDS), b.get(15, java.util.concurrent.TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200, 409);
        }
        var updated = firstPickup(owner);
        assertThat(updated.get("agencyId").asString()).isIn(fes.toString(), rabat.toString());
        assertThat(updated.get("version").asLong()).isEqualTo(version + 1);
        mvc.perform(get("/api/v1/tenants/{tenantId}/audit-events", owner.tenantId())
                        .param("action", "SHIPMENT_AGENCY_ASSIGNED").with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void collectedPickupCannotBeCancelledEvenIfMissionStillPlanned() throws Exception {
        var owner = carrier();
        var booking = confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        var mission = planPickup(owner, agency(owner, "FES"));
        UUID missionId = UUID.fromString(mission.get("id").asString());
        transactions.executeWithoutResult(tx -> {
            var shipment = shipments.findAllByBookingId(booking.getId()).getFirst();
            shipment.markReadyForPickup();
            shipment.changeStatus(ShipmentStatus.PICKED_UP, NOW);
        });
        mvc.perform(post("/api/v1/tenants/{t}/missions/{m}/cancel", owner.tenantId(), missionId)
                        .with(jwt().jwt(j -> j.subject(owner.userId().toString())))
                        .contentType("application/json").content("{\"reason\":\"Replanifier\"}"))
                .andExpect(status().isConflict());
        assertThat(missions.findById(missionId).orElseThrow().getStatus().name()).isEqualTo("PLANNED");
        assertThat(shipments.findAllByBookingId(booking.getId()).getFirst().getStatus()).isEqualTo(ShipmentStatus.PICKED_UP);
        mvc.perform(get(QUEUE, owner.tenantId()).with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void pickupProposalRequiresDriverAcceptanceAndCancellationRevokesAndNotifies() throws Exception {
        var owner = carrier();
        confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        UUID agencyId = agency(owner, "FES");
        var m = planPickup(owner, agencyId);
        UUID id = UUID.fromString(m.get("id").asString());
        var resource = availableDriver(owner, agencyId, "A");
        var other = availableDriver(owner, agencyId, "B");
        UUID vehicle = resource.vehicleId();
        String assign = "/api/v1/tenants/{t}/missions/{m}/assign";
        String cancel = "/api/v1/tenants/{t}/missions/{m}/cancel";
        String inbox = "/api/v1/tenants/{t}/my-mission-notifications";
        String direct = assignmentBody(resource.driverId(), vehicle, true, m.get("version").asLong());
        mvc.perform(post(assign, owner.tenantId(), id).with(jwt().jwt(j -> j.subject(owner.userId().toString())))
                .contentType("application/json").content(direct)).andExpect(status().isUnprocessableEntity());
        String body = assignmentBody(resource.driverId(), vehicle, false, m.get("version").asLong());
        UUID outside = employee(owner, EmployeeRole.DISPATCHER, agency(owner, "RABAT"));
        mvc.perform(post(assign, owner.tenantId(), id).with(jwt().jwt(j -> j.subject(outside.toString())))
                .contentType("application/json").content(body)).andExpect(status().isNotFound());
        mvc.perform(post(assign, owner.tenantId(), id).with(jwt().jwt(j -> j.subject(owner.userId().toString())))
                .contentType("application/json").content(body)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PLANNED")).andExpect(jsonPath("$.assignment.status").value("PROPOSED"));
        mvc.perform(get(inbox, owner.tenantId()).with(jwt().jwt(j -> j.subject(resource.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].templateCode").value("PICKUP_PROPOSED"))
                .andExpect(jsonPath("$[0].missionId").value(id.toString()));
        mvc.perform(get(inbox, owner.tenantId()).with(jwt().jwt(j -> j.subject(other.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/tenants/{t}/my-missions", owner.tenantId()).param("from", "2026-12-30").param("to", "2026-12-30")
                .with(jwt().jwt(j -> j.subject(resource.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].assignment.status").value("PROPOSED"))
                .andExpect(jsonPath("$[0].senderAddress").doesNotExist()).andExpect(jsonPath("$[0].recipientPhone").doesNotExist());
        mvc.perform(post("/api/v1/tenants/{t}/my-missions/{m}/accept", owner.tenantId(), id)
                .with(jwt().jwt(j -> j.subject(other.userId().toString())))).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/tenants/{t}/my-missions/{m}/accept", owner.tenantId(), id)
                .with(jwt().jwt(j -> j.subject(resource.userId().toString())))).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"));
        mvc.perform(post(cancel, owner.tenantId(), id).with(jwt().jwt(j -> j.subject(outside.toString())))
                .contentType("application/json").content(JSON.createObjectNode().put("reason", "Replanifier").toString())).andExpect(status().isNotFound());
        mvc.perform(post(cancel, owner.tenantId(), id).with(jwt().jwt(j -> j.subject(owner.userId().toString())))
                .contentType("application/json").content(JSON.createObjectNode().put("reason", " ").toString())).andExpect(status().isBadRequest());
        for (int i = 0; i < 2; i++) {
            mvc.perform(post(cancel, owner.tenantId(), id).with(jwt().jwt(j -> j.subject(owner.userId().toString())))
                    .contentType("application/json").content(JSON.createObjectNode().put("reason", "Replanifier").toString()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"))
                    .andExpect(jsonPath("$.history[0].status").value("REVOKED"));
        }
        mvc.perform(get(inbox, owner.tenantId()).with(jwt().jwt(j -> j.subject(resource.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].templateCode").value("PICKUP_CANCELLED"));
        mvc.perform(get(QUEUE, owner.tenantId()).with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void pickupRejectsInsufficientCapacityAndConcurrentVehicleOverlap() throws Exception {
        var owner = carrier();
        UUID agencyId = agency(owner, "FES");
        confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        var first = planPickup(owner, agencyId);
        confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        var second = planPickup(owner, agencyId);
        var a = availableDriver(owner, agencyId, "A");
        var b = availableDriver(owner, agencyId, "B");
        UUID shared = vehicle(owner, agencyId, "SHARED", "1000");
        UUID small = vehicle(owner, agencyId, "SMALL", "0.01");
        String assign = "/api/v1/tenants/{t}/missions/{m}/assign";
        UUID firstId = UUID.fromString(first.get("id").asString());
        UUID secondId = UUID.fromString(second.get("id").asString());
        mvc.perform(post(assign, owner.tenantId(), firstId).with(jwt().jwt(j -> j.subject(owner.userId().toString())))
                .contentType("application/json").content(assignmentBody(a.driverId(), small, false, first.get("version").asLong())))
                .andExpect(status().isUnprocessableEntity());
        var gate = new java.util.concurrent.CountDownLatch(1);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var one = pool.submit(() -> {
                gate.await();
                return mvc.perform(post(assign, owner.tenantId(), firstId).with(jwt().jwt(j -> j.subject(owner.userId().toString())))
                        .contentType("application/json").content(assignmentBody(a.driverId(), shared, false, first.get("version").asLong())))
                        .andReturn().getResponse().getStatus();
            });
            var two = pool.submit(() -> {
                gate.await();
                return mvc.perform(post(assign, owner.tenantId(), secondId).with(jwt().jwt(j -> j.subject(owner.userId().toString())))
                        .contentType("application/json").content(assignmentBody(b.driverId(), shared, false, second.get("version").asLong())))
                        .andReturn().getResponse().getStatus();
            });
            gate.countDown();
            assertThat(List.of(one.get(30, java.util.concurrent.TimeUnit.SECONDS),
                    two.get(30, java.util.concurrent.TimeUnit.SECONDS))).containsExactlyInAnyOrder(200, 409);
        }
    }

    @Test
    void pickupReassignmentKeepsHistoryAndNotifiesOnlyConcernedDrivers() throws Exception {
        var owner = carrier();
        UUID agencyId = agency(owner, "FES");
        confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        var m = planPickup(owner, agencyId);
        UUID id = UUID.fromString(m.get("id").asString());
        var a = availableDriver(owner, agencyId, "A");
        var b = availableDriver(owner, agencyId, "B");
        String assign = "/api/v1/tenants/{t}/missions/{m}/assign";
        String inbox = "/api/v1/tenants/{t}/my-mission-notifications";
        var first = JSON.readTree(mvc.perform(post(assign, owner.tenantId(), id)
                        .with(jwt().jwt(j -> j.subject(owner.userId().toString()))).contentType("application/json")
                        .content(assignmentBody(a.driverId(), a.vehicleId(), false, m.get("version").asLong())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        mvc.perform(post(assign, owner.tenantId(), id).with(jwt().jwt(j -> j.subject(owner.userId().toString())))
                .contentType("application/json").content(assignmentBody(b.driverId(), b.vehicleId(), false, first.get("version").asLong())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.assignment.driverId").value(b.driverId().toString()))
                .andExpect(jsonPath("$.history.length()").value(2))
                .andExpect(jsonPath("$.history[0].status").value("REVOKED"));
        mvc.perform(get(inbox, owner.tenantId()).with(jwt().jwt(j -> j.subject(a.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].templateCode").value("PICKUP_REVOKED"));
        mvc.perform(get(inbox, owner.tenantId()).with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isForbidden());
    }

    @Test
    void pickupRejectsOffDutyAndResourcesOutsideDispatcherAgencyOrTenant() throws Exception {
        var owner = carrier();
        UUID fes = agency(owner, "FES");
        UUID rabat = agency(owner, "RABAT");
        confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        var m = planPickup(owner, fes);
        UUID id = UUID.fromString(m.get("id").asString());
        var a = availableDriver(owner, fes, "A");
        var b = availableDriver(owner, rabat, "B");
        var external = carrier();
        var foreign = availableDriver(external, agency(external, "CASA"), "X");
        UUID scoped = employee(owner, EmployeeRole.DISPATCHER, fes);
        String assign = "/api/v1/tenants/{t}/missions/{m}/assign";
        long version = m.get("version").asLong();
        mvc.perform(post(assign, owner.tenantId(), id).with(jwt().jwt(j -> j.subject(scoped.toString())))
                .contentType("application/json").content(assignmentBody(b.driverId(), b.vehicleId(), false, version)))
                .andExpect(status().isNotFound());
        mvc.perform(post(assign, owner.tenantId(), id).with(jwt().jwt(j -> j.subject(scoped.toString())))
                .contentType("application/json").content(assignmentBody(foreign.driverId(), a.vehicleId(), false, version)))
                .andExpect(status().isNotFound());
        driverService.endShift(a.userId(), owner.tenantId());
        mvc.perform(post(assign, owner.tenantId(), id).with(jwt().jwt(j -> j.subject(scoped.toString())))
                .contentType("application/json").content(assignmentBody(a.driverId(), a.vehicleId(), false, version)))
                .andExpect(status().isUnprocessableEntity());
        assertThat(missions.findByIdAndTenantId(id, owner.tenantId()).orElseThrow().activeAssignment()).isEmpty();
    }

    @Test
    void driverDeclineAlertsDispatcherAndRevokedProposalCannotStart() throws Exception {
        var owner = carrier();
        UUID agencyId = agency(owner, "FES");
        confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        var m = planPickup(owner, agencyId);
        UUID id = UUID.fromString(m.get("id").asString());
        var a = availableDriver(owner, agencyId, "A");
        var b = availableDriver(owner, agencyId, "B");
        var proposal = propose(owner, m, a);
        String path = "/api/v1/tenants/{t}/my-missions/{m}/";
        mvc.perform(post(path + "start", owner.tenantId(), id).with(jwt().jwt(j -> j.subject(a.userId().toString()))))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(post(path + "decline", owner.tenantId(), id).with(jwt().jwt(j -> j.subject(a.userId().toString())))
                .contentType("application/json").content(JSON.createObjectNode().put("reason", "Indisponible").toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PLANNED"))
                .andExpect(jsonPath("$.history[0].status").value("DECLINED"));
        mvc.perform(get("/api/v1/tenants/{t}/dispatch-notifications", owner.tenantId())
                .with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].templateCode").value("PICKUP_DECLINED"))
                .andExpect(jsonPath("$[0].missionId").value(id.toString()));
        var current = JSON.readTree(mvc.perform(get("/api/v1/tenants/{t}/missions/{m}", owner.tenantId(), id)
                .with(jwt().jwt(j -> j.subject(owner.userId().toString())))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        propose(owner, current, b);
        mvc.perform(post(path + "accept", owner.tenantId(), id).with(jwt().jwt(j -> j.subject(a.userId().toString()))))
                .andExpect(status().isNotFound());
        mvc.perform(post(path + "accept", owner.tenantId(), id).with(jwt().jwt(j -> j.subject(b.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ASSIGNED"));
        driverService.endShift(b.userId(), owner.tenantId());
        mvc.perform(post(path + "start", owner.tenantId(), id).with(jwt().jwt(j -> j.subject(b.userId().toString()))))
                .andExpect(status().isUnprocessableEntity());
        driverService.startShift(b.userId(), owner.tenantId(), b.vehicleId());
        mvc.perform(post(path + "start", owner.tenantId(), id).with(jwt().jwt(j -> j.subject(b.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IN_PROGRESS"));
    }

    private tools.jackson.databind.JsonNode propose(Owner owner, tools.jackson.databind.JsonNode m, DriverResource resource) throws Exception {
        return JSON.readTree(mvc.perform(post("/api/v1/tenants/{t}/missions/{m}/assign", owner.tenantId(), m.get("id").asString())
                .with(jwt().jwt(j -> j.subject(owner.userId().toString()))).contentType("application/json")
                .content(assignmentBody(resource.driverId(), resource.vehicleId(), false, m.get("version").asLong())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    @Test
    void scanChecksReadyExpectedParcelWithoutChangingCustody() throws Exception {
        var pickup = startedPickup(true);
        String url = "/api/v1/tenants/{t}/my-missions/{m}/pickup-scan";
        var outside = availableDriver(pickup.owner(), pickup.agencyId(), "OUTSIDE");
        String correct = scanBody(pickup.barcode(), "DAMAGED");
        mvc.perform(post(url, pickup.owner().tenantId(), pickup.missionId())
                .with(jwt().jwt(j -> j.subject(outside.userId().toString())))
                .contentType("application/json").content(correct)).andExpect(status().isNotFound());
        mvc.perform(post(url, pickup.owner().tenantId(), pickup.missionId())
                .with(jwt().jwt(j -> j.subject(pickup.driver().userId().toString())))
                .contentType("application/json").content(scanBody("WRONG-BARCODE", "GOOD")))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(post(url, pickup.owner().tenantId(), pickup.missionId())
                .with(jwt().jwt(j -> j.subject(pickup.driver().userId().toString())))
                .contentType("application/json").content(correct)).andExpect(status().isOk())
                .andExpect(jsonPath("$.matched").value(true)).andExpect(jsonPath("$.damagePhotoRequired").value(true));
        assertThat(shipments.findByTenantIdAndId(pickup.owner().tenantId(), pickup.shipmentId()).orElseThrow().getStatus())
                .isEqualTo(ShipmentStatus.READY_FOR_PICKUP);
        assertThat(missions.findById(pickup.missionId()).orElseThrow().getStatus().name()).isEqualTo("IN_PROGRESS");
        var unready = startedPickup(false);
        mvc.perform(post(url, unready.owner().tenantId(), unready.missionId())
                .with(jwt().jwt(j -> j.subject(unready.driver().userId().toString())))
                .contentType("application/json").content(scanBody(unready.barcode(), "GOOD")))
                .andExpect(status().isConflict());
    }

    private static String scanBody(String barcode, String condition) {
        return JSON.createObjectNode().put("barcode", barcode).put("condition", condition).toString();
    }

    private record StartedPickup(Owner owner, UUID agencyId, UUID shipmentId, UUID missionId,
                                 UUID parcelId, UUID legId, String barcode, DriverResource driver) {}

    private StartedPickup startedPickup(boolean ready) throws Exception {
        return startedPickup(ready, ELIGIBLE);
    }

    private StartedPickup startedPickup(boolean ready, String snapshot) throws Exception {
        var owner = carrier();
        UUID agencyId = agency(owner, "FES");
        confirmed(owner, PickupMode.HOME_PICKUP, snapshot, null);
        var row = firstPickup(owner);
        UUID shipmentId = UUID.fromString(row.get("shipmentId").asString());
        if (ready) transactions.executeWithoutResult(tx -> shipments.findByTenantIdAndId(owner.tenantId(), shipmentId)
                .orElseThrow().markReadyForPickup());
        var m = planPickup(owner, agencyId);
        UUID missionId = UUID.fromString(m.get("id").asString());
        var resource = availableDriver(owner, agencyId, "A");
        propose(owner, m, resource);
        for (String action : List.of("accept", "start")) {
            mvc.perform(post("/api/v1/tenants/{t}/my-missions/{m}/" + action, owner.tenantId(), missionId)
                    .with(jwt().jwt(j -> j.subject(resource.userId().toString())))).andExpect(status().isOk());
        }
        return new StartedPickup(owner, agencyId, shipmentId, missionId, UUID.fromString(row.get("parcelId").asString()),
                UUID.fromString(m.get("transportLegId").asString()), row.get("barcode").asString(), resource);
    }

    @Test
    void absentSenderFailureIsRecordedOnceAndReturnsPickupToPlanning() throws Exception {
        var pickup = startedPickup(true);
        var owner = pickup.owner();
        var driver = pickup.driver();
        var token = jwt().jwt(j -> j.subject(driver.userId().toString()));
        String failureUrl = "/api/v1/tenants/{t}/my-missions/{m}/fail";
        String key = "failure-" + UUID.randomUUID();
        String absent = "{\"reason\":\"ABSENT\"}";
        var result = mvc.perform(post(failureUrl, owner.tenantId(), pickup.missionId())
                        .with(token).header("Idempotency-Key", key).contentType("application/json").content(absent))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.failureReason").value("ABSENT")).andReturn().getResponse().getContentAsString();
        mvc.perform(get("/api/v1/tenants/{t}/dispatch-notifications", owner.tenantId())
                .with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].templateCode").value("PICKUP_FAILED"))
                .andExpect(jsonPath("$[0].failureReason").value("ABSENT"));
        String replay = mvc.perform(post(failureUrl, owner.tenantId(), pickup.missionId())
                        .with(token).header("Idempotency-Key", key).contentType("application/json").content(absent))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(replay).isEqualTo(result);
        mvc.perform(post(failureUrl, owner.tenantId(), pickup.missionId()).with(token)
                        .header("Idempotency-Key", key).contentType("application/json").content("{\"reason\":\"OTHER\"}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(post(failureUrl, owner.tenantId(), pickup.missionId()).with(token)
                        .header("Idempotency-Key", key + "-new").contentType("application/json").content(absent))
                .andExpect(status().isConflict());
        assertThat(firstPickup(owner).get("shipmentId").asString()).isEqualTo(pickup.shipmentId().toString());
        assertThat(firstPickup(owner).get("status").asString()).isEqualTo("READY_FOR_PICKUP");
        assertThat(jdbc.queryForObject("select count(*) from tracking.tracking_event where mission_id = ? and event_type = 'FAILED'",
                Long.class, pickup.missionId())).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select count(*) from tracking.tracking_event where mission_id = ? and event_type = 'SCAN_PICKUP'",
                Long.class, pickup.missionId())).isZero();
        var row = firstPickup(owner);
        String request = "{\"scheduledDate\":\"2026-12-31\",\"version\":" + row.get("version").asLong() + "}";
        var replanned = JSON.readTree(mvc.perform(post(QUEUE + "/{shipmentId}/plan", owner.tenantId(), pickup.shipmentId())
                .with(jwt().jwt(j -> j.subject(owner.userId().toString()))).contentType("application/json").content(request))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        mvc.perform(post(QUEUE + "/{shipmentId}/plan", owner.tenantId(), pickup.shipmentId())
                .with(jwt().jwt(j -> j.subject(owner.userId().toString()))).contentType("application/json").content(request))
                .andExpect(status().isConflict());
        assertThat(replanned.get("id").asString()).isNotEqualTo(pickup.missionId().toString());
        assertThat(replanned.get("transportLegId").asString()).isEqualTo(pickup.legId().toString());
        mvc.perform(get(QUEUE, owner.tenantId()).with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void missingParcelFailurePreservesCreatedCustodyAndChecksTenantAndDriver() throws Exception {
        var pickup = startedPickup(false);
        var owner = pickup.owner();
        var other = availableDriver(owner, pickup.agencyId(), "OUT");
        var foreign = carrier();
        var foreignDriver = availableDriver(foreign, agency(foreign, "FES"), "FOREIGN");
        String url = "/api/v1/tenants/{t}/my-missions/{m}/fail";
        String body = "{\"reason\":\"MISSING_PARCEL\"}";
        mvc.perform(post(url, owner.tenantId(), pickup.missionId())
                .with(jwt().jwt(j -> j.subject(other.userId().toString()))).contentType("application/json").content(body))
                .andExpect(status().isNotFound());
        mvc.perform(post(url, foreign.tenantId(), pickup.missionId())
                .with(jwt().jwt(j -> j.subject(foreignDriver.userId().toString()))).contentType("application/json").content(body))
                .andExpect(status().isNotFound());
        mvc.perform(post(url, owner.tenantId(), pickup.missionId())
                .with(jwt().jwt(j -> j.subject(pickup.driver().userId().toString()))).contentType("application/json").content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.failureReason").value("MISSING_PARCEL"));
        assertThat(firstPickup(owner).get("status").asString()).isEqualTo("CREATED");
        assertThat(jdbc.queryForObject("select count(*) from tracking.tracking_event where mission_id = ? and event_type = 'FAILED'",
                Long.class, pickup.missionId())).isEqualTo(1L);
    }

    @Test
    void dispatcherPlansDirectDeliveryOnlyAfterPickupWithSameResources() throws Exception {
        var pickup = startedPickup(true);
        var owner = pickup.owner();
        var admin = jwt().jwt(j -> j.subject(owner.userId().toString()));
        String url = "/api/v1/tenants/{t}/missions/{m}/plan-delivery";
        var prior = missions.findById(pickup.missionId()).orElseThrow();
        mvc.perform(post(url, owner.tenantId(), pickup.missionId()).with(admin).contentType("application/json")
                .content(deliveryPlanBody(prior.getVersion()))).andExpect(status().isConflict());
        confirmCollectedPickup(pickup);
        var source = missions.findById(pickup.missionId()).orElseThrow();
        UUID outsider = employee(owner, EmployeeRole.DISPATCHER, agency(owner, "RABAT"));
        var body = deliveryPlanBody(source.getVersion());
        mvc.perform(post(url, owner.tenantId(), pickup.missionId()).with(jwt().jwt(j -> j.subject(outsider.toString())))
                .contentType("application/json").content(body)).andExpect(status().isNotFound());
        var delivery = JSON.readTree(mvc.perform(post(url, owner.tenantId(), pickup.missionId()).with(admin)
                .contentType("application/json").content(body)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("DELIVERY")).andExpect(jsonPath("$.status").value("PLANNED"))
                .andExpect(jsonPath("$.assignment.status").value("PROPOSED"))
                .andExpect(jsonPath("$.assignment.driverId").value(pickup.driver().driverId().toString()))
                .andExpect(jsonPath("$.assignment.vehicleId").value(pickup.driver().vehicleId().toString()))
                .andExpect(jsonPath("$.transportLegId").value(pickup.legId().toString()))
                .andReturn().getResponse().getContentAsString());
        UUID deliveryId = UUID.fromString(delivery.get("id").asString());
        mvc.perform(post(url, owner.tenantId(), pickup.missionId()).with(admin)
                .contentType("application/json").content(body)).andExpect(status().isConflict());
        var token = jwt().jwt(j -> j.subject(pickup.driver().userId().toString()));
        String execution = "/api/v1/tenants/{t}/my-missions/{m}/";
        mvc.perform(post(execution + "start", owner.tenantId(), deliveryId).with(token)).andExpect(status().isUnprocessableEntity());
        mvc.perform(post(execution + "accept", owner.tenantId(), deliveryId).with(token)).andExpect(status().isOk());
        mvc.perform(post(execution + "start", owner.tenantId(), deliveryId).with(token)).andExpect(status().isOk());
        assertThat(shipments.findByTenantIdAndId(owner.tenantId(), pickup.shipmentId()).orElseThrow().getStatus())
                .isEqualTo(ShipmentStatus.PICKED_UP);
        transactions.executeWithoutResult(tx -> assertThat(missions.findById(deliveryId).orElseThrow().getParcels())
                .anyMatch(parcel -> parcel.parcelId().equals(pickup.parcelId()) && parcel.scannedAt() == null));
    }

    @Test
    void acceptedDeliveryLoadRecordsTransitOnceAndPreservesMissionExecution() throws Exception {
        var pickup = startedPickup(true);
        var owner = pickup.owner();
        confirmCollectedPickup(pickup);
        var source = missions.findById(pickup.missionId()).orElseThrow();
        var delivery = JSON.readTree(mvc.perform(post("/api/v1/tenants/{t}/missions/{m}/plan-delivery", owner.tenantId(), pickup.missionId())
                .with(jwt().jwt(j -> j.subject(owner.userId().toString()))).contentType("application/json")
                .content(deliveryPlanBody(source.getVersion()))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        UUID deliveryId = UUID.fromString(delivery.get("id").asString());
        var driver = pickup.driver();
        var token = jwt().jwt(j -> j.subject(driver.userId().toString()));
        String base = "/api/v1/tenants/{t}/my-missions/{m}/";
        var body = JSON.createObjectNode().put("barcode", pickup.barcode()).put("occurredAt", Instant.now().toString());
        var key = UUID.randomUUID().toString();
        mvc.perform(post(base + "scan-load", owner.tenantId(), deliveryId).with(token)
                .header("Idempotency-Key", key).contentType("application/json").content(body.toString())).andExpect(status().isConflict());
        mvc.perform(post(base + "accept", owner.tenantId(), deliveryId).with(token)).andExpect(status().isOk());
        mvc.perform(post(base + "start", owner.tenantId(), deliveryId).with(token)).andExpect(status().isOk());
        var other = availableDriver(owner, pickup.agencyId(), "LOAD-OUT");
        mvc.perform(post(base + "scan-load", owner.tenantId(), deliveryId).with(jwt().jwt(j -> j.subject(other.userId().toString())))
                .header("Idempotency-Key", key).contentType("application/json").content(body.toString())).andExpect(status().isNotFound());
        var wrong = body.deepCopy().put("barcode", "NOT-EXPECTED");
        mvc.perform(post(base + "scan-load", owner.tenantId(), deliveryId).with(token)
                .header("Idempotency-Key", key).contentType("application/json").content(wrong.toString())).andExpect(status().isUnprocessableEntity());
        assertThat(shipments.findByTenantIdAndId(owner.tenantId(), pickup.shipmentId()).orElseThrow().getStatus()).isEqualTo(ShipmentStatus.PICKED_UP);
        String loaded = mvc.perform(post(base + "scan-load", owner.tenantId(), deliveryId).with(token)
                .header("Idempotency-Key", key).contentType("application/json").content(body.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.shipmentStatus").value("IN_TRANSIT"))
                .andExpect(jsonPath("$.missionStatus").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.occurredAt").exists()).andExpect(jsonPath("$.receivedAt").exists())
                .andReturn().getResponse().getContentAsString();
        String replay = mvc.perform(post(base + "scan-load", owner.tenantId(), deliveryId).with(token)
                .header("Idempotency-Key", key).contentType("application/json").content(body.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(replay).isEqualTo(loaded);
        mvc.perform(post(base + "scan-load", owner.tenantId(), deliveryId).with(token)
                .header("Idempotency-Key", key).contentType("application/json").content(wrong.toString())).andExpect(status().isUnprocessableEntity());
        mvc.perform(post(base + "scan-load", owner.tenantId(), deliveryId).with(token)
                .header("Idempotency-Key", UUID.randomUUID().toString()).contentType("application/json").content(body.toString())).andExpect(status().isConflict());
        mvc.perform(post(base + "complete", owner.tenantId(), deliveryId).with(token)).andExpect(status().isConflict());
        transactions.executeWithoutResult(tx -> {
            var shipment = shipments.findByTenantIdAndId(owner.tenantId(), pickup.shipmentId()).orElseThrow();
            assertThat(shipment.getStatus()).isEqualTo(ShipmentStatus.IN_TRANSIT);
            assertThat(shipment.getParcels().getFirst().getStatus()).isEqualTo(ShipmentStatus.IN_TRANSIT);
            assertThat(shipment.getLegs().getFirst().getStatus().name()).isEqualTo("STARTED");
            assertThat(missions.findById(deliveryId).orElseThrow().getStatus().name()).isEqualTo("IN_PROGRESS");
        });
        assertThat(jdbc.queryForObject("select count(*) from tracking.tracking_event where mission_id = ? and event_type = 'SCAN_LOAD'", Long.class, deliveryId)).isEqualTo(1L);
    }

    @Test
    void deliveryFailureRequiresPrivatePhotoAndIsIdempotent() throws Exception {
        var pickup = startedPickup(true);
        var owner = pickup.owner();
        confirmCollectedPickup(pickup);
        UUID id = planInitialDelivery(pickup);
        String base = "/api/v1/tenants/{t}/my-missions/{m}/";
        var token = jwt().jwt(j -> j.subject(pickup.driver().userId().toString()));
        startAndDepartDelivery(pickup, id, pickup.driver().userId(), false);
        var body = JSON.createObjectNode().put("reason", "ABSENT").put("occurredAt", Instant.now().toString());
        String key = UUID.randomUUID().toString();
        mvc.perform(post(base + "fail-delivery", owner.tenantId(), id).with(token).header("Idempotency-Key", key)
                .contentType("application/json").content(body.toString())).andExpect(status().isUnprocessableEntity());
        var outsider = availableDriver(owner, pickup.agencyId(), "FAIL-OUT");
        var otherToken = jwt().jwt(j -> j.subject(outsider.userId().toString()));
        var image = new org.springframework.mock.web.MockMultipartFile("file", "door.png", "image/png", testProofImage());
        var photo = JSON.readTree(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(base + "delivery-failure-photos", owner.tenantId(), id)
                .file(image).with(token)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asString();
        body.put("photoId", photo).put("comment", "No response");
        mvc.perform(post(base + "fail-delivery", owner.tenantId(), id).with(otherToken).header("Idempotency-Key", key)
                .contentType("application/json").content(body.toString())).andExpect(status().isNotFound());
        var ready = new java.util.concurrent.CountDownLatch(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        String failurePayload = body.toString();
        java.util.concurrent.Callable<String> call = () -> {
            ready.countDown();
            if (!start.await(10, java.util.concurrent.TimeUnit.SECONDS)) throw new IllegalStateException("Start timeout");
            return mvc.perform(post(base + "fail-delivery", owner.tenantId(), id)
                    .with(jwt().jwt(j -> j.subject(pickup.driver().userId().toString()))).header("Idempotency-Key", key)
                    .contentType("application/json").content(failurePayload)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.missionStatus").value("FAILED")).andExpect(jsonPath("$.shipmentStatus").value("DELIVERY_FAILED"))
                    .andReturn().getResponse().getContentAsString();
        };
        String failed;
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var a = executor.submit(call);
            var b = executor.submit(call);
            assertThat(ready.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            start.countDown();
            failed = a.get(20, java.util.concurrent.TimeUnit.SECONDS);
            assertThat(b.get(20, java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(failed);
        }
        assertThat(jdbc.queryForObject("select count(*) from tracking.tracking_event where mission_id=? and event_type='FAILED'", Long.class, id)).isEqualTo(1L);
        assertThat(mvc.perform(post(base + "fail-delivery", owner.tenantId(), id).with(token).header("Idempotency-Key", key)
                .contentType("application/json").content(body.toString())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).isEqualTo(failed);
        mvc.perform(post(base + "fail-delivery", owner.tenantId(), id).with(token).header("Idempotency-Key", key)
                .contentType("application/json").content(body.deepCopy().put("comment", "Other").toString())).andExpect(status().isUnprocessableEntity());
        var planner = jwt().jwt(j -> j.subject(owner.userId().toString()));
        mvc.perform(get("/api/v1/tenants/{t}/delivery-failures", owner.tenantId()).with(planner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].attempts").value(1))
                .andExpect(jsonPath("$.content[0].reason").value("ABSENT"))
                .andExpect(jsonPath("$.content[0].photoId").value(photo));
        mvc.perform(get("/api/v1/tenants/{t}/missions/{m}/delivery-failure-photos/{proofId}", owner.tenantId(), id, photo).with(planner))
                .andExpect(status().isOk());
        mvc.perform(get(base + "delivery-failure-photos/{proofId}", owner.tenantId(), id, photo).with(otherToken)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/tenants/{t}/dispatch-notifications", owner.tenantId()).with(planner))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].templateCode").value("DELIVERY_FAILED"));
        assertThat(jdbc.queryForObject("select count(*) from shipment.proof_of_delivery where shipment_id=?", Long.class, pickup.shipmentId())).isZero();
        mvc.perform(get("/api/v1/tenants/{t}/shipments/{s}/history", owner.tenantId(), pickup.shipmentId()).with(planner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.shipment.status").value("DELIVERY_FAILED"))
                .andExpect(jsonPath("$.events[3].type").value("FAILED"))
                .andExpect(jsonPath("$.events[3].reason").value("ABSENT"))
                .andExpect(jsonPath("$.events[3].comment").value("No response"))
                .andExpect(jsonPath("$.events[3].proofs[0].id").value(photo))
                .andExpect(jsonPath("$.events[3].proofs[0].kind").value("DELIVERY_FAILURE_PHOTO"));
    }

    @Test
    void deliveryRetriesCountOnlyRealAttemptsAndStopAtThirdFailure() throws Exception {
        var pickup = startedPickup(true);
        confirmCollectedPickup(pickup);
        UUID id = planInitialDelivery(pickup);
        var owner = pickup.owner();
        var first = pickup.driver();
        startAndDepartDelivery(pickup, id, first.userId(), false);
        var second = availableDriver(owner, pickup.agencyId(), "RETRY");
        failDeliveryRefused(owner, id, first.userId());
        UUID cancelled = retryDelivery(pickup, id, second);
        var planner = jwt().jwt(j -> j.subject(owner.userId().toString()));
        mvc.perform(post("/api/v1/tenants/{t}/missions/{m}/cancel", owner.tenantId(), cancelled).with(planner)
                .contentType("application/json").content("{\"reason\":\"Replanification\"}")).andExpect(status().isOk());
        assertThat(missions.executedDeliveryCount(owner.tenantId(), pickup.parcelId())).isEqualTo(1);
        String payload = retryBody(id, second);
        var ready = new java.util.concurrent.CountDownLatch(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.Callable<org.springframework.test.web.servlet.MvcResult> call = () -> {
            ready.countDown();
            if (!start.await(10, java.util.concurrent.TimeUnit.SECONDS)) throw new IllegalStateException("Start timeout");
            return mvc.perform(post("/api/v1/tenants/{t}/missions/{m}/retry-delivery", owner.tenantId(), id)
                    .with(jwt().jwt(j -> j.subject(owner.userId().toString())))
                    .contentType("application/json").content(payload)).andReturn();
        };
        UUID retry1;
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var a = executor.submit(call);
            var b = executor.submit(call);
            assertThat(ready.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            start.countDown();
            var results = List.of(a.get(20, java.util.concurrent.TimeUnit.SECONDS), b.get(20, java.util.concurrent.TimeUnit.SECONDS));
            assertThat(results.stream().map(r -> r.getResponse().getStatus()).toList()).containsExactlyInAnyOrder(201, 409);
            retry1 = UUID.fromString(JSON.readTree(results.stream().filter(r -> r.getResponse().getStatus() == 201)
                    .findFirst().orElseThrow().getResponse().getContentAsString()).get("id").asString());
        }
        assertThat(shipments.findByTenantIdAndId(owner.tenantId(), pickup.shipmentId()).orElseThrow().getStatus()).isEqualTo(ShipmentStatus.DELIVERY_FAILED);
        mvc.perform(post("/api/v1/tenants/{t}/missions/{m}/retry-delivery", owner.tenantId(), id).with(planner)
                .contentType("application/json").content(retryBody(id, second))).andExpect(status().isConflict());
        mvc.perform(get("/api/v1/tenants/{t}/delivery-failures", owner.tenantId()).with(planner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].attempts").value(1))
                .andExpect(jsonPath("$.content[0].activeRetry").value(true));
        startAndDepartDelivery(pickup, retry1, second.userId(), true);
        failDeliveryRefused(owner, retry1, second.userId());
        mvc.perform(post("/api/v1/tenants/{t}/missions/{m}/retry-delivery", owner.tenantId(), id).with(planner)
                .contentType("application/json").content(retryBody(id, first))).andExpect(status().isConflict());
        UUID retry2 = retryDelivery(pickup, retry1, first);
        startAndDepartDelivery(pickup, retry2, first.userId(), true);
        failDeliveryRefused(owner, retry2, first.userId());
        mvc.perform(get("/api/v1/tenants/{t}/delivery-failures", owner.tenantId()).with(planner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].attempts").value(3))
                .andExpect(jsonPath("$.content[0].maxAttempts").value(3))
                .andExpect(jsonPath("$.content[0].decisionRequired").value(true))
                .andExpect(jsonPath("$.content[0].canRetry").value(false));
        mvc.perform(post("/api/v1/tenants/{t}/missions/{m}/retry-delivery", owner.tenantId(), retry2).with(planner)
                .contentType("application/json").content(retryBody(retry2, second))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DELIVERY_ATTEMPT_LIMIT"));
        assertThat(shipments.findByTenantIdAndId(owner.tenantId(), pickup.shipmentId()).orElseThrow().getStatus()).isEqualTo(ShipmentStatus.DELIVERY_FAILED);
        assertThat(jdbc.queryForObject("select count(*) from notification.delivery_notice where shipment_id=? and template_code='OUT_FOR_DELIVERY'", Long.class, pickup.shipmentId())).isEqualTo(3L);
    }

    @Test
    void configuredLimitStopsAfterFirstRealFailure() throws Exception {
        String snapshot = ((tools.jackson.databind.node.ObjectNode) JSON.readTree(ELIGIBLE)).put("maxDeliveryAttempts", 1).toString();
        var pickup = startedPickup(true, snapshot);
        confirmCollectedPickup(pickup);
        UUID missionId = planInitialDelivery(pickup);
        startAndDepartDelivery(pickup, missionId, pickup.driver().userId(), false);
        failDeliveryRefused(pickup.owner(), missionId, pickup.driver().userId());
        var planner = jwt().jwt(j -> j.subject(pickup.owner().userId().toString()));
        mvc.perform(get("/api/v1/tenants/{t}/delivery-failures", pickup.owner().tenantId()).with(planner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].attempts").value(1))
                .andExpect(jsonPath("$.content[0].maxAttempts").value(1))
                .andExpect(jsonPath("$.content[0].decisionRequired").value(true));
        mvc.perform(post("/api/v1/tenants/{t}/missions/{m}/retry-delivery", pickup.owner().tenantId(), missionId).with(planner)
                .contentType("application/json").content(retryBody(missionId, pickup.driver())))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DELIVERY_ATTEMPT_LIMIT"));
    }

    private String retryBody(UUID sourceId, DriverResource resource) {
        return JSON.createObjectNode().put("scheduledDate", "2026-12-31")
                .put("version", missions.findById(sourceId).orElseThrow().getVersion())
                .put("driverId", resource.driverId().toString()).put("vehicleId", resource.vehicleId().toString()).toString();
    }

    private UUID retryDelivery(StartedPickup pickup, UUID failedId, DriverResource resource) throws Exception {
        var result = JSON.readTree(mvc.perform(post("/api/v1/tenants/{t}/missions/{m}/retry-delivery", pickup.owner().tenantId(), failedId)
                .with(jwt().jwt(j -> j.subject(pickup.owner().userId().toString()))).contentType("application/json")
                .content(retryBody(failedId, resource))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.assignment.driverId").value(resource.driverId().toString()))
                .andExpect(jsonPath("$.transportLegId").value(pickup.legId().toString()))
                .andReturn().getResponse().getContentAsString());
        return UUID.fromString(result.get("id").asString());
    }

    private void failDeliveryRefused(Owner owner, UUID missionId, UUID driverUserId) throws Exception {
        var body = JSON.createObjectNode().put("reason", "REFUSED").put("occurredAt", Instant.now().toString());
        mvc.perform(post("/api/v1/tenants/{t}/my-missions/{m}/fail-delivery", owner.tenantId(), missionId)
                .with(jwt().jwt(j -> j.subject(driverUserId.toString()))).header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType("application/json").content(body.toString())).andExpect(status().isOk());
    }

    private UUID planInitialDelivery(StartedPickup pickup) throws Exception {
        var source = missions.findById(pickup.missionId()).orElseThrow();
        return UUID.fromString(JSON.readTree(mvc.perform(post("/api/v1/tenants/{t}/missions/{m}/plan-delivery", pickup.owner().tenantId(), pickup.missionId())
                .with(jwt().jwt(j -> j.subject(pickup.owner().userId().toString()))).contentType("application/json")
                .content(deliveryPlanBody(source.getVersion()))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asString());
    }

    private void startAndDepartDelivery(StartedPickup pickup, UUID missionId, UUID driverUserId, boolean retry) throws Exception {
        var token = jwt().jwt(j -> j.subject(driverUserId.toString()));
        String base = "/api/v1/tenants/{t}/my-missions/{m}/";
        UUID tenant = pickup.owner().tenantId();
        for (String action : List.of("accept", "start")) mvc.perform(post(base + action, tenant, missionId).with(token)).andExpect(status().isOk());
        var load = JSON.createObjectNode().put("barcode", pickup.barcode()).put("occurredAt", Instant.now().toString());
        mvc.perform(post(base + "scan-load", tenant, missionId).with(token).header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType("application/json").content(load.toString())).andExpect(status().isOk())
                .andExpect(jsonPath("$.shipmentStatus").value(retry ? "DELIVERY_FAILED" : "IN_TRANSIT"));
        mvc.perform(post(base + "depart-delivery", tenant, missionId).with(token).header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType("application/json").content(JSON.createObjectNode().put("occurredAt", Instant.now().toString()).toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.shipmentStatus").value("OUT_FOR_DELIVERY"));
    }

    @Test
    void departureAndDeliveryProofAreAtomicPrivateAndIdempotent() throws Exception {
        var pickup = startedPickup(true);
        var owner = pickup.owner();
        confirmCollectedPickup(pickup);
        var source = missions.findById(pickup.missionId()).orElseThrow();
        var delivery = JSON.readTree(mvc.perform(post("/api/v1/tenants/{t}/missions/{m}/plan-delivery", owner.tenantId(), pickup.missionId())
                .with(jwt().jwt(j -> j.subject(owner.userId().toString()))).contentType("application/json")
                .content(deliveryPlanBody(source.getVersion()))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        UUID id = UUID.fromString(delivery.get("id").asString());
        var token = jwt().jwt(j -> j.subject(pickup.driver().userId().toString()));
        String base = "/api/v1/tenants/{t}/my-missions/{m}/";
        mvc.perform(post(base + "accept", owner.tenantId(), id).with(token)).andExpect(status().isOk());
        mvc.perform(post(base + "start", owner.tenantId(), id).with(token)).andExpect(status().isOk());
        var departure = JSON.createObjectNode().put("occurredAt", Instant.now().toString());
        String key = UUID.randomUUID().toString();
        mvc.perform(post(base + "depart-delivery", owner.tenantId(), id).with(token)
                .header("Idempotency-Key", key).contentType("application/json").content(departure.toString())).andExpect(status().isConflict());
        var load = JSON.createObjectNode().put("barcode", pickup.barcode()).put("occurredAt", Instant.now().toString());
        mvc.perform(post(base + "scan-load", owner.tenantId(), id).with(token).header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType("application/json").content(load.toString())).andExpect(status().isOk());
        departure.put("occurredAt", Instant.now().toString());
        var other = availableDriver(owner, pickup.agencyId(), "POD-OUT");
        var outsider = jwt().jwt(j -> j.subject(other.userId().toString()));
        mvc.perform(post(base + "depart-delivery", owner.tenantId(), id).with(outsider)
                .header("Idempotency-Key", key).contentType("application/json").content(departure.toString())).andExpect(status().isNotFound());
        var departed = mvc.perform(post(base + "depart-delivery", owner.tenantId(), id).with(token)
                .header("Idempotency-Key", key).contentType("application/json").content(departure.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.shipmentStatus").value("OUT_FOR_DELIVERY"))
                .andReturn().getResponse().getContentAsString();
        assertThat(mvc.perform(post(base + "depart-delivery", owner.tenantId(), id).with(token)
                .header("Idempotency-Key", key).contentType("application/json").content(departure.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).isEqualTo(departed);
        mvc.perform(post(base + "depart-delivery", owner.tenantId(), id).with(token)
                .header("Idempotency-Key", UUID.randomUUID().toString()).contentType("application/json").content(departure.toString())).andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("select count(*) from notification.delivery_notice where shipment_id=? and template_code='OUT_FOR_DELIVERY'", Long.class, pickup.shipmentId())).isEqualTo(1L);
        var signature = new org.springframework.mock.web.MockMultipartFile("file", "signature.png", "image/png", testProofImage());
        var proof = JSON.readTree(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(base + "delivery-signatures", owner.tenantId(), id)
                .file(signature).with(token)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asString();
        mvc.perform(get(base + "delivery-signatures/{proofId}", owner.tenantId(), id, proof).with(outsider)).andExpect(status().isNotFound());
        var body = JSON.createObjectNode().put("barcode", pickup.barcode()).put("recipientName", "Test recipient")
                .put("signatureId", proof).put("occurredAt", Instant.now().toString());
        String podKey = UUID.randomUUID().toString();
        mvc.perform(post(base + "confirm-delivery", owner.tenantId(), id).with(token).header("Idempotency-Key", podKey)
                .contentType("application/json").content(body.toString())).andExpect(status().isUnprocessableEntity());
        body.put("locationJustification", "GPS unavailable");
        mvc.perform(post(base + "confirm-delivery", owner.tenantId(), id).with(token).header("Idempotency-Key", podKey)
                .contentType("application/json").content(body.deepCopy().put("barcode", "WRONG").toString())).andExpect(status().isUnprocessableEntity());
        var result = mvc.perform(post(base + "confirm-delivery", owner.tenantId(), id).with(token).header("Idempotency-Key", podKey)
                .contentType("application/json").content(body.toString())).andExpect(status().isOk())
                .andExpect(jsonPath("$.shipmentStatus").value("DELIVERED")).andExpect(jsonPath("$.missionStatus").value("COMPLETED"))
                .andReturn().getResponse().getContentAsString();
        assertThat(mvc.perform(post(base + "confirm-delivery", owner.tenantId(), id).with(token).header("Idempotency-Key", podKey)
                .contentType("application/json").content(body.toString())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).isEqualTo(result);
        mvc.perform(post(base + "confirm-delivery", owner.tenantId(), id).with(token).header("Idempotency-Key", podKey)
                .contentType("application/json").content(body.deepCopy().put("recipientName", "Changed").toString())).andExpect(status().isUnprocessableEntity());
        mvc.perform(post(base + "confirm-delivery", owner.tenantId(), id).with(token).header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType("application/json").content(body.toString())).andExpect(status().isConflict());
        assertThat(mvc.perform(post(base + "depart-delivery", owner.tenantId(), id).with(token)
                .header("Idempotency-Key", key).contentType("application/json").content(departure.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).isEqualTo(departed);
        mvc.perform(post(base + "depart-delivery", owner.tenantId(), id).with(token)
                .header("Idempotency-Key", key).contentType("application/json").content(departure.deepCopy().put("occurredAt", Instant.now().plusSeconds(2).toString()).toString()))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(post(base + "fail-delivery", owner.tenantId(), id).with(token)
                .header("Idempotency-Key", UUID.randomUUID().toString()).contentType("application/json")
                .content(JSON.createObjectNode().put("reason", "REFUSED").put("occurredAt", Instant.now().toString()).toString()))
                .andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("select count(*) from tracking.tracking_event where mission_id=? and event_type in ('OUT_FOR_DELIVERY','DELIVERED')", Long.class, id)).isEqualTo(2L);
        mvc.perform(get("/api/v1/tenants/{t}/missions/{m}/delivery-signatures/{proofId}", owner.tenantId(), id, proof)
                .with(jwt().jwt(j -> j.subject(owner.userId().toString())))).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select count(*) from shipment.proof_of_delivery where shipment_id=? and latitude is null and longitude is null", Long.class, pickup.shipmentId())).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select count(*) from notification.delivery_notice where shipment_id=?", Long.class, pickup.shipmentId())).isEqualTo(2L);
        mvc.perform(get("/api/v1/tenants/{t}/shipments/{s}/history", owner.tenantId(), pickup.shipmentId())
                .with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.shipment.status").value("DELIVERED"))
                .andExpect(jsonPath("$.events[0].type").value("SCAN_PICKUP"))
                .andExpect(jsonPath("$.events[1].type").value("SCAN_LOAD"))
                .andExpect(jsonPath("$.events[2].type").value("OUT_FOR_DELIVERY"))
                .andExpect(jsonPath("$.events[3].type").value("DELIVERED"))
                .andExpect(jsonPath("$.events[3].proofs[0].id").value(proof))
                .andExpect(jsonPath("$.events[3].proofs[0].kind").value("DELIVERY_SIGNATURE"))
                .andExpect(jsonPath("$.events[3].latitude").doesNotExist());
        transactions.executeWithoutResult(tx -> {
            var shipment = shipments.findByTenantIdAndId(owner.tenantId(), pickup.shipmentId()).orElseThrow();
            assertThat(shipment.getStatus()).isEqualTo(ShipmentStatus.DELIVERED);
            assertThat(shipment.getParcels().getFirst().getStatus()).isEqualTo(ShipmentStatus.DELIVERED);
            assertThat(shipment.getLegs().getFirst().getStatus().name()).isEqualTo("COMPLETED");
        });
    }

    @Test
    void dispatcherHistoryDisplaysConfirmedPickupAndPrivateEvidence() throws Exception {
        var pickup = startedPickup(true);
        var owner = pickup.owner();
        UUID scoped = employee(owner, EmployeeRole.DISPATCHER, pickup.agencyId());
        var token = jwt().jwt(j -> j.subject(scoped.toString()));
        String path = "/api/v1/tenants/{t}/shipments/{s}/history";
        mvc.perform(get(path, owner.tenantId(), pickup.shipmentId()).with(token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.shipment.status").value("READY_FOR_PICKUP"))
                .andExpect(jsonPath("$.events").isEmpty()).andExpect(jsonPath("$.missions[0].id").value(pickup.missionId().toString()))
                .andExpect(jsonPath("$.segments[0].status").value("PLANNED"));
        var proof = uploadProof(pickup, "RECOVERY_PHOTO", testProofImage()).get("id").asString();
        var body = JSON.createObjectNode().put("barcode", pickup.barcode()).put("condition", "GOOD")
                .put("recoveryProofId", proof).put("occurredAt", Instant.now().toString());
        var fact = JSON.readTree(mvc.perform(post("/api/v1/tenants/{t}/my-missions/{m}/confirm-pickup", owner.tenantId(), pickup.missionId())
                .with(jwt().jwt(j -> j.subject(pickup.driver().userId().toString()))).header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType("application/json").content(body.toString())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        mvc.perform(get(path, owner.tenantId(), pickup.shipmentId()).with(token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.shipment.status").value("PICKED_UP"))
                .andExpect(jsonPath("$.segments[0].status").value("STARTED"))
                .andExpect(jsonPath("$.parcels[0].status").value("PICKED_UP"))
                .andExpect(jsonPath("$.events.length()").value(1))
                .andExpect(jsonPath("$.events[0].type").value("SCAN_PICKUP"))
                .andExpect(jsonPath("$.events[0].source").value("DRIVER_APP"))
                .andExpect(jsonPath("$.events[0].actorEmployeeId").isNotEmpty())
                .andExpect(jsonPath("$.events[0].occurredAt").value(fact.get("occurredAt").asString()))
                .andExpect(jsonPath("$.events[0].receivedAt").value(fact.get("receivedAt").asString()))
                .andExpect(jsonPath("$.events[0].proofs[0].id").value(proof))
                .andExpect(jsonPath("$.events[0].proofs[0].kind").value("RECOVERY_PHOTO"))
                .andExpect(jsonPath("$.events[0].payload").doesNotExist())
                .andExpect(jsonPath("$.missions[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$.missions[0].history[0].status").value("ACCEPTED"));
        mvc.perform(get("/api/v1/tenants/{t}/missions/{m}/pickup-proofs/{p}", owner.tenantId(), pickup.missionId(), proof)
                .with(token)).andExpect(status().isOk());
    }

    @Test
    void dispatcherHistoryKeepsLateFactsWithoutChangingStateAndRejectsOtherScopes() throws Exception {
        var pickup = startedPickup(true);
        var owner = pickup.owner();
        confirmCollectedPickup(pickup);
        UUID scoped = employee(owner, EmployeeRole.DISPATCHER, pickup.agencyId());
        UUID outside = employee(owner, EmployeeRole.DISPATCHER, agency(owner, "RABAT"));
        var other = carrier();
        var scopedToken = jwt().jwt(j -> j.subject(scoped.toString()));
        var otherAgency = jwt().jwt(j -> j.subject(outside.toString()));
        var otherTenant = jwt().jwt(j -> j.subject(other.userId().toString()));
        String path = "/api/v1/tenants/{t}/shipments/{s}/history";
        String list = "/api/v1/tenants/{t}/shipments";
        var value = JSON.readTree(mvc.perform(get(path, owner.tenantId(), pickup.shipmentId()).with(scopedToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        var original = value.get("events").get(0);
        String proof = original.get("proofs").get(0).get("id").asString();
        String tracking = value.get("shipment").get("trackingNumber").asString();
        var occurred = Instant.parse(original.get("occurredAt").asString()).minusSeconds(30);
        var received = Instant.parse(original.get("receivedAt").asString()).plusSeconds(60);
        UUID eventId = UUID.randomUUID();
        // A late observation already accepted by the event journal: a fixture, not a new write API.
        jdbc.update("""
                insert into tracking.tracking_event
                (id, shipment_id, parcel_id, transport_leg_id, event_type, occurred_at, received_at, source, idempotency_key, payload)
                values (?, ?, ?, ?, 'EXCEPTION', ?, ?, 'SYSTEM', ?, cast(? as jsonb))
                """, eventId, pickup.shipmentId(), pickup.parcelId(), pickup.legId(),
                java.sql.Timestamp.from(occurred), java.sql.Timestamp.from(received), "late:" + eventId,
                "{\"internal\":\"private debug data\"}");
        mvc.perform(get(path, owner.tenantId(), pickup.shipmentId()).with(scopedToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.shipment.status").value("PICKED_UP"))
                .andExpect(jsonPath("$.events.length()").value(2))
                .andExpect(jsonPath("$.events[0].id").value(eventId.toString()))
                .andExpect(jsonPath("$.events[0].type").value("EXCEPTION"))
                .andExpect(jsonPath("$.events[0].source").value("SYSTEM"))
                .andExpect(jsonPath("$.events[0].receivedAt").value(received.toString()))
                .andExpect(jsonPath("$.events[0].payload").doesNotExist())
                .andExpect(jsonPath("$.events[1].type").value("SCAN_PICKUP"))
                .andExpect(jsonPath("$.events[1].proofs[0].id").value(proof));
        mvc.perform(get(list, owner.tenantId()).param("tracking", tracking.toLowerCase(java.util.Locale.ROOT)).param("size", "1").with(scopedToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(pickup.shipmentId().toString()));
        mvc.perform(get(list, owner.tenantId()).param("tracking", tracking).with(otherAgency))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        var unassigned = confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        UUID emptyId = shipments.findAllByBookingId(unassigned.getId()).getFirst().getId();
        mvc.perform(get(path, owner.tenantId(), emptyId).with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.shipment.status").value("CREATED"))
                .andExpect(jsonPath("$.events").isEmpty()).andExpect(jsonPath("$.segments").isEmpty())
                .andExpect(jsonPath("$.missions").isEmpty());
        mvc.perform(get(path, owner.tenantId(), emptyId).with(scopedToken)).andExpect(status().isNotFound());
        mvc.perform(get(path, owner.tenantId(), pickup.shipmentId()).with(otherAgency)).andExpect(status().isNotFound());
        mvc.perform(get(path, other.tenantId(), pickup.shipmentId()).with(otherTenant)).andExpect(status().isNotFound());
        mvc.perform(get(path, owner.tenantId(), pickup.shipmentId()).with(otherTenant)).andExpect(status().isNotFound());
        mvc.perform(get(path, owner.tenantId(), pickup.shipmentId()).with(jwt().jwt(j -> j.subject(pickup.driver().userId().toString()))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/tenants/{t}/missions/{m}/pickup-proofs/{p}", owner.tenantId(), pickup.missionId(), proof)
                .with(otherAgency)).andExpect(status().isNotFound());
    }

    @Test
    void individualTrackingIsRestrictedToReservationOwner() throws Exception {
        var owner = carrier();
        String registration = """
                {"account":{"email":"individual-%s@example.test","password":"motdepasse42","firstName":"Client","lastName":"Test","locale":"fr"},"marketingConsent":false}
                """;
        var first = JSON.readTree(mvc.perform(post("/api/v1/customers/register/individual").contentType("application/json")
                .content(registration.formatted(UUID.randomUUID()))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        var other = JSON.readTree(mvc.perform(post("/api/v1/customers/register/individual").contentType("application/json")
                .content(registration.formatted(UUID.randomUUID()))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        // The individual booking creation flow is not part of this increment: use a persisted confirmed reservation fixture.
        var booking = Booking.draft(new Booking.NewBooking(BookingChannel.MARKETPLACE, UUID.fromString(first.get("customerId").asString()),
                owner.tenantId(), UUID.randomUUID(), UUID.randomUUID(), PickupMode.HOME_PICKUP, null, null, null, null), NOW);
        booking.attachQuote(UUID.randomUUID(), Money.of("59", "MAD"), "{}", null);
        booking.submitWithoutPrepayment();
        booking.confirm(NOW, Booking.newTrackingNumber());
        bookings.saveAndFlush(booking);
        var shipment = org.saas.logisphere.shipment.infrastructure.entity.Shipment.createForBooking(booking.getId(), owner.tenantId(), booking.getTrackingNumber(),
                booking.getSenderAddressId(), booking.getRecipientAddressId(), false, null, NOW);
        shipment.addParcel(BigDecimal.ONE, null, null, null, null, null, false, false);
        shipments.saveAndFlush(shipment);
        var firstToken = jwt().jwt(j -> j.subject(first.get("userId").asString()));
        var otherToken = jwt().jwt(j -> j.subject(other.get("userId").asString()));
        String list = "/api/v1/customers/me/bookings";
        mvc.perform(get(list).with(firstToken)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get(list).with(otherToken)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get(list + "/{id}/history", booking.getId()).with(firstToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CREATED")).andExpect(jsonPath("$.carrierName").isNotEmpty());
        mvc.perform(get(list + "/{id}/history", booking.getId()).with(otherToken)).andExpect(status().isNotFound());
        String manage = list + "/{id}/guest-tracking";
        mvc.perform(get(manage, booking.getId()).with(otherToken)).andExpect(status().isNotFound());
        mvc.perform(post(manage + "/revoke", booking.getId()).with(otherToken)).andExpect(status().isNotFound());
        var link = JSON.readTree(mvc.perform(get(manage, booking.getId()).with(firstToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String guestToken = link.get("url").asString().split("#token=", 2)[1];
        var guestIp = (org.springframework.test.web.servlet.request.RequestPostProcessor) request -> {
            request.setRemoteAddr("192.0.2.24"); return request;
        };
        mvc.perform(get("/api/v1/public/tracking/guest").header("X-Guest-Tracking-Token", guestToken).with(guestIp))
                .andExpect(status().isOk()).andExpect(jsonPath("$.trackingNumber").value(booking.getTrackingNumber()))
                .andExpect(jsonPath("$.totalAmount").doesNotExist()).andExpect(jsonPath("$.bookingId").doesNotExist())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));
        mvc.perform(post(manage + "/revoke", booking.getId()).with(firstToken)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/public/tracking/guest").header("X-Guest-Tracking-Token", guestToken).with(guestIp))
                .andExpect(status().isNotFound());
    }

    @Test
    void publicTrackingReturnsOnlyConfirmedStagesAndKnownEta() throws Exception {
        var pickup = startedPickup(true);
        String tracking = pickup.barcode().substring(0, pickup.barcode().length() - 2);
        String path = "/api/v1/public/tracking";
        var ip = (org.springframework.test.web.servlet.request.RequestPostProcessor) request -> {
            request.setRemoteAddr("192.0.2.11"); return request;
        };
        mvc.perform(get(path).param("trackingNumber", tracking).with(ip))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("READY_FOR_PICKUP"))
                .andExpect(jsonPath("$.lastCity").doesNotExist()).andExpect(jsonPath("$.estimatedDeliveryAt").doesNotExist());
        confirmCollectedPickup(pickup);
        var eta = Instant.parse("2027-01-02T12:00:00Z");
        jdbc.update("update shipment.shipment set estimated_delivery_at=? where id=?", java.sql.Timestamp.from(eta), pickup.shipmentId());
        var body = mvc.perform(get(path).param("trackingNumber", tracking.toLowerCase(java.util.Locale.ROOT)).with(ip))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PICKED_UP"))
                .andExpect(jsonPath("$.lastCity").value("Fes")).andExpect(jsonPath("$.estimatedDeliveryAt").value(eta.toString()))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andReturn().getResponse().getContentAsString();
        assertThat(JSON.readTree(body).propertyNames()).containsExactlyInAnyOrder("status", "lastCity", "estimatedDeliveryAt");
    }

    @Test
    void publicTrackingCountsInvalidAndUnknownNumbersAndRejectsIpSpoofing() throws Exception {
        String path = "/api/v1/public/tracking";
        var ip = (org.springframework.test.web.servlet.request.RequestPostProcessor) request -> {
            request.setRemoteAddr("192.0.2.12"); return request;
        };
        for (int i = 0; i < 20; i++) {
            var response = mvc.perform(get(path).param("trackingNumber", i % 2 == 0 ? "invalid!" : "LS000000000000").with(ip)
                    .header("X-Forwarded-For", "198.51.100." + i));
            if (i % 2 == 0) response.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("TRACKING_NUMBER_INVALID"));
            else response.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        }
        var limited = mvc.perform(get(path).param("trackingNumber", "LS000000000000").with(ip).header("X-Forwarded-For", "203.0.113.1"))
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("TRACKING_RATE_LIMITED"))
                .andReturn().getResponse();
        assertThat(Integer.parseInt(limited.getHeader("Retry-After"))).isBetween(1, 60);
        mvc.perform(get(path + "/guest").with(ip).header("X-Guest-Tracking-Token", "invalid"))
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("TRACKING_RATE_LIMITED"));
        mvc.perform(get(path).param("trackingNumber", "LS000000000000").with(request -> {
            request.setRemoteAddr("192.0.2.13"); return request;
        })).andExpect(status().isNotFound());
    }

    private String deliveryPlanBody(long version) {
        return "{\"scheduledDate\":\"2026-12-31\",\"version\":" + version + "}";
    }

    private void confirmCollectedPickup(StartedPickup pickup) throws Exception {
        var proof = uploadProof(pickup, "RECOVERY_PHOTO", testProofImage()).get("id").asString();
        var body = JSON.createObjectNode().put("barcode", pickup.barcode()).put("condition", "GOOD")
                .put("recoveryProofId", proof).put("occurredAt", Instant.now().toString());
        mvc.perform(post("/api/v1/tenants/{t}/my-missions/{m}/confirm-pickup", pickup.owner().tenantId(), pickup.missionId())
                .with(jwt().jwt(j -> j.subject(pickup.driver().userId().toString()))).header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType("application/json").content(body.toString())).andExpect(status().isOk());
    }

    @Test
    void linkedPickupCannotBeCompletedThroughGenericMissionAction() throws Exception {
        var pickup = startedPickup(true);
        mvc.perform(post("/api/v1/tenants/{t}/my-missions/{m}/complete", pickup.owner().tenantId(), pickup.missionId())
                .with(jwt().jwt(j -> j.subject(pickup.driver().userId().toString()))))
                .andExpect(status().isConflict());
        assertThat(shipments.findByTenantIdAndId(pickup.owner().tenantId(), pickup.shipmentId()).orElseThrow().getStatus())
                .isEqualTo(ShipmentStatus.READY_FOR_PICKUP);
        assertThat(missions.findById(pickup.missionId()).orElseThrow().getStatus().name()).isEqualTo("IN_PROGRESS");
    }

    @Test
    void authenticatedPickupWithPrivateProofIsAtomicAndIdempotent() throws Exception {
        var pickup = startedPickup(true);
        var driver = pickup.driver();
        var other = availableDriver(pickup.owner(), pickup.agencyId(), "OUT");
        var token = jwt().jwt(j -> j.subject(driver.userId().toString()));
        String url = "/api/v1/tenants/{t}/my-missions/{m}/confirm-pickup";
        String proofUrl = "/api/v1/tenants/{t}/my-missions/{m}/pickup-proofs";
        var now = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        var body = JSON.createObjectNode().put("barcode", pickup.barcode()).put("condition", "DAMAGED")
                .put("occurredAt", now.toString());
        mvc.perform(post(url, pickup.owner().tenantId(), pickup.missionId()).with(token).header("Idempotency-Key", "pickup-1")
                .contentType("application/json").content(body.toString()))
                .andExpect(status().isUnprocessableEntity());
        byte[] png = testProofImage();
        var invalid = new org.springframework.mock.web.MockMultipartFile("file", "fake.png", "image/png", new byte[]{1,2,3});
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(proofUrl, pickup.owner().tenantId(), pickup.missionId())
                .file(invalid).param("kind", "RECOVERY_PHOTO").with(token)).andExpect(status().isUnprocessableEntity());
        var proof = uploadProof(pickup, "RECOVERY_SIGNATURE", png);
        var proofId = proof.get("id").asString();
        body.put("recoveryProofId", proofId);
        mvc.perform(post(url, pickup.owner().tenantId(), pickup.missionId()).with(token).header("Idempotency-Key", "pickup-1")
                .contentType("application/json").content(body.toString())).andExpect(status().isUnprocessableEntity());
        var damageId = uploadProof(pickup, "DAMAGE_PHOTO", png).get("id").asString();
        body.put("damagePhotoId", damageId);
        mvc.perform(get(proofUrl + "/{proofId}", pickup.owner().tenantId(), pickup.missionId(), proofId)
                .with(jwt().jwt(j -> j.subject(other.userId().toString())))).andExpect(status().isNotFound());
        mvc.perform(get(proofUrl + "/{proofId}", pickup.owner().tenantId(), pickup.missionId(), proofId)
                .with(token)).andExpect(status().isOk());
        mvc.perform(post(url, pickup.owner().tenantId(), pickup.missionId())
                .with(jwt().jwt(j -> j.subject(other.userId().toString()))).header("Idempotency-Key", "pickup-1")
                .contentType("application/json").content(body.toString())).andExpect(status().isNotFound());
        assertThat(shipments.findByTenantIdAndId(pickup.owner().tenantId(), pickup.shipmentId()).orElseThrow().getStatus())
                .isEqualTo(ShipmentStatus.READY_FOR_PICKUP);
        assertThat(missions.findById(pickup.missionId()).orElseThrow().getStatus().name()).isEqualTo("IN_PROGRESS");
        assertThat(jdbc.queryForObject("select count(*) from tracking.tracking_event where mission_id = ? and event_type = 'SCAN_PICKUP'",
                Long.class, pickup.missionId())).isZero();
        String payload = body.toString();
        var gate = new java.util.concurrent.CountDownLatch(1);
        String response;
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<String> confirm = () -> {
                gate.await();
                return mvc.perform(post(url, pickup.owner().tenantId(), pickup.missionId())
                                .with(jwt().jwt(j -> j.subject(driver.userId().toString())))
                                .header("Idempotency-Key", "pickup-1").contentType("application/json").content(payload))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.missionStatus").value("COMPLETED"))
                        .andExpect(jsonPath("$.shipmentStatus").value("PICKED_UP")).andReturn().getResponse().getContentAsString();
            };
            var one = pool.submit(confirm);
            var two = pool.submit(confirm);
            gate.countDown();
            response = one.get(20, java.util.concurrent.TimeUnit.SECONDS);
            assertThat(two.get(20, java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(response);
        }
        String replay = mvc.perform(post(url, pickup.owner().tenantId(), pickup.missionId()).with(token)
                        .header("Idempotency-Key", "pickup-1").contentType("application/json").content(body.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(replay).isEqualTo(response);
        mvc.perform(post("/api/v1/tenants/{t}/my-missions/{m}/fail", pickup.owner().tenantId(), pickup.missionId())
                .with(token).header("Idempotency-Key", "late-failure").contentType("application/json")
                .content("{\"reason\":\"ABSENT\"}")).andExpect(status().isConflict());
        body.put("condition", "GOOD");
        mvc.perform(post(url, pickup.owner().tenantId(), pickup.missionId()).with(token)
                        .header("Idempotency-Key", "pickup-1").contentType("application/json").content(body.toString()))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(post(url, pickup.owner().tenantId(), pickup.missionId()).with(token)
                        .header("Idempotency-Key", "pickup-2").contentType("application/json").content(body.toString()))
                .andExpect(status().isConflict());
        mvc.perform(get(QUEUE, pickup.owner().tenantId()).with(jwt().jwt(j -> j.subject(pickup.owner().userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        transactions.executeWithoutResult(tx -> {
            var shipment = shipments.findByTenantIdAndId(pickup.owner().tenantId(), pickup.shipmentId()).orElseThrow();
            assertThat(shipment.getStatus()).isEqualTo(ShipmentStatus.PICKED_UP);
            assertThat(shipment.getParcels().getFirst().getStatus()).isEqualTo(ShipmentStatus.PICKED_UP);
            assertThat(shipment.getLegs().getFirst().getStatus().name()).isEqualTo("STARTED");
            var mission = missions.findById(pickup.missionId()).orElseThrow();
            assertThat(mission.getStatus().name()).isEqualTo("COMPLETED");
            assertThat(mission.getParcels().iterator().next().scannedAt()).isNotNull();
        });
        assertThat(jdbc.queryForObject("select count(*) from tracking.tracking_event where mission_id = ? and event_type = 'SCAN_PICKUP'",
                Long.class, pickup.missionId())).isEqualTo(1L);
        mvc.perform(get("/api/v1/tenants/{t}/dispatch-notifications", pickup.owner().tenantId())
                .with(jwt().jwt(j -> j.subject(pickup.owner().userId().toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].templateCode").value("PICKUP_COMPLETED"));
        mvc.perform(get("/api/v1/tenants/{t}/missions/{m}/pickup-proofs/{proofId}", pickup.owner().tenantId(), pickup.missionId(), proofId)
                .with(jwt().jwt(j -> j.subject(pickup.owner().userId().toString())))).andExpect(status().isOk());
    }

    private static byte[] testProofImage() throws Exception {
        var image = new java.awt.image.BufferedImage(16, 16, java.awt.image.BufferedImage.TYPE_INT_RGB);
        image.setRGB(7, 7, 0xFFFFFF);
        var out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    private tools.jackson.databind.JsonNode uploadProof(StartedPickup pickup, String kind, byte[] bytes) throws Exception {
        return JSON.readTree(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(
                "/api/v1/tenants/{t}/my-missions/{m}/pickup-proofs", pickup.owner().tenantId(), pickup.missionId())
                .file(new org.springframework.mock.web.MockMultipartFile("file", "proof.png", "image/png", bytes))
                .param("kind", kind).with(jwt().jwt(j -> j.subject(pickup.driver().userId().toString()))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private static String assignmentBody(UUID driverId, UUID vehicleId, boolean direct, long version) {
        return JSON.createObjectNode().put("driverId", driverId.toString()).put("vehicleId", vehicleId.toString())
                .put("directAcceptance", direct).put("version", version).toString();
    }

    private record DriverResource(UUID userId, UUID driverId, UUID vehicleId) {}

    private DriverResource availableDriver(Owner owner, UUID agencyId, String label) {
        UUID user = employee(owner, EmployeeRole.DRIVER, agencyId);
        UUID employeeId = tenants.requireMembership(owner.tenantId(), user, EmployeeRole.DRIVER).employeeId();
        var driver = driverService.create(owner.userId(), owner.tenantId(),
                new org.saas.logisphere.driver.dto.CreateDriverRequest(employeeId, "B12345", List.of("B"),
                        LocalDate.of(2035, 12, 31), List.of("FRAGILE", "ADR")));
        UUID vehicle = vehicle(owner, agencyId, label, "1000");
        driverService.startShift(user, owner.tenantId(), vehicle);
        return new DriverResource(user, driver.id(), vehicle);
    }

    private UUID vehicle(Owner owner, UUID agencyId, String label, String capacity) {
        return fleetService.register(owner.userId(), owner.tenantId(),
                new org.saas.logisphere.fleet.dto.CreateVehicleRequest(label + "-" + UUID.randomUUID().toString().substring(0, 8),
                        label, org.saas.logisphere.fleet.dto.VehicleType.VAN, new java.math.BigDecimal(capacity),
                        new java.math.BigDecimal("10"), agencyId, List.of(), LocalDate.of(2035, 12, 31),
                        LocalDate.of(2035, 12, 31))).id();
    }

    private tools.jackson.databind.JsonNode planPickup(Owner owner, UUID agencyId) throws Exception {
        var row = firstPickup(owner);
        UUID shipmentId = UUID.fromString(row.get("shipmentId").asString());
        mvc.perform(post(QUEUE + "/{shipmentId}/assign-agency", owner.tenantId(), shipmentId)
                .with(jwt().jwt(j -> j.subject(owner.userId().toString()))).contentType("application/json")
                .content(assignmentPayload(agencyId, row.get("version").asLong()))).andExpect(status().isOk());
        return JSON.readTree(mvc.perform(post(QUEUE + "/{shipmentId}/plan", owner.tenantId(), shipmentId)
                .with(jwt().jwt(j -> j.subject(owner.userId().toString()))).contentType("application/json")
                .content("{\"scheduledDate\":\"2026-12-30\",\"version\":" + firstPickup(owner).get("version").asLong() + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }
    private tools.jackson.databind.JsonNode firstPickup(Owner owner) throws Exception {
        return JSON.readTree(mvc.perform(get(QUEUE, owner.tenantId()).with(jwt().jwt(j -> j.subject(owner.userId().toString()))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("content").get(0);
    }

    private static String assignmentPayload(UUID agencyId, long version) {
        return "{\"agencyId\":\"%s\",\"version\":%d}".formatted(agencyId, version);
    }

    private UUID agency(Owner owner, String code) {
        return carriers.openAgency(owner.userId(), owner.tenantId(), new NewAgency(code, code,
                new Address("Rue A", null, code, null, "20000", "MA", null, null), false)).id();
    }

    @Test
    void myTenantMembershipExposesOnlyOwnAgencyScope() throws Exception {
        var owner = carrier();
        UUID agency = agency(owner, "FES");
        UUID scoped = employee(owner, EmployeeRole.DISPATCHER, agency);
        mvc.perform(get("/api/v1/tenants/mine").with(jwt().jwt(j -> j.subject(scoped.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].agencyId").value(agency.toString()));
    }

    @Test
    void expressComesBeforeStandardAcrossPagesWithoutRelaxingOtherRules() throws Exception {
        var owner = carrier();
        var standard = confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        var express = confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE.replace("STANDARD", "EXPRESS"), null);
        confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE.replace("STANDARD", "EXPRESS").replace("SIGNATURE", "OTP"), null);
        confirmed(owner, PickupMode.HOME_PICKUP, ELIGIBLE.replace("STANDARD", "EXPRESS"), Money.of("50.00", "MAD"));
        var auth = jwt().jwt(j -> j.subject(owner.userId().toString()));
        mvc.perform(get(QUEUE, owner.tenantId()).param("size", "1").with(auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].trackingNumber").value(express.getTrackingNumber()))
                .andExpect(jsonPath("$.content[0].serviceType").value("EXPRESS"));
        mvc.perform(get(QUEUE, owner.tenantId()).param("size", "1").param("page", "1").with(auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].trackingNumber").value(standard.getTrackingNumber()))
                .andExpect(jsonPath("$.content[0].serviceType").value("STANDARD"));
    }

    @Test
    void paginationAndMembershipAreScopedToTenantAndAgency() throws Exception {
        var a = carrier();
        var b = carrier();
        var first = confirmed(a, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        var second = confirmed(a, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        confirmed(b, PickupMode.HOME_PICKUP, ELIGIBLE, null);
        var globalDispatcher = employee(a, EmployeeRole.DISPATCHER, null);
        var scopedDispatcher = employee(a, EmployeeRole.DISPATCHER, UUID.randomUUID());
        var driver = employee(a, EmployeeRole.DRIVER, null);
        String page0 = mvc.perform(get(QUEUE, a.tenantId()).param("size", "1")
                        .with(jwt().jwt(j -> j.subject(globalDispatcher.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2)).andExpect(jsonPath("$.content.length()").value(1))
                .andReturn().getResponse().getContentAsString();
        String page1 = mvc.perform(get(QUEUE, a.tenantId()).param("size", "1").param("page", "1")
                        .with(jwt().jwt(j -> j.subject(globalDispatcher.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.content.length()").value(1)).andReturn().getResponse().getContentAsString();
        assertThat(page0 + page1).contains(first.getTrackingNumber(), second.getTrackingNumber());
        assertThat(page0).isNotEqualTo(page1);
        mvc.perform(get(QUEUE, a.tenantId()).param("page", "-1").param("size", "500")
                        .with(jwt().jwt(j -> j.subject(globalDispatcher.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(100));
        mvc.perform(get(QUEUE, a.tenantId()).param("page", "invalid")
                        .with(jwt().jwt(j -> j.subject(globalDispatcher.toString()))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        mvc.perform(get(QUEUE, a.tenantId()).with(jwt().jwt(j -> j.subject(scopedDispatcher.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get(QUEUE, a.tenantId()).with(jwt().jwt(j -> j.subject(b.userId().toString()))))
                .andExpect(status().isNotFound());
        mvc.perform(get(QUEUE, a.tenantId()).with(jwt().jwt(j -> j.subject(driver.toString()))))
                .andExpect(status().isForbidden());
        mvc.perform(get(QUEUE, a.tenantId())).andExpect(status().isUnauthorized());
    }

    private UUID employee(Owner owner, EmployeeRole role, UUID agencyId) {
        var invited = tenants.inviteEmployee(owner.userId(), owner.tenantId(), new InviteEmployee(
                role.name().toLowerCase() + "-" + UUID.randomUUID() + "@example.test", role, agencyId, "fr"));
        tenants.activatePendingMemberships(invited.userId());
        return invited.userId();
    }

    private Booking confirmed(Owner owner, PickupMode mode, String snapshot, Money cod) throws Exception {
        return confirmed(owner, mode, snapshot, cod, null);
    }

    private Booking confirmed(Owner owner, PickupMode mode, String snapshot, Money cod, Instant start) throws Exception {
        var booking = pending(owner.tenantId(), mode, snapshot, cod, start);
        mvc.perform(post("/api/v1/tenants/{tenantId}/bookings/{bookingId}/accept", owner.tenantId(), booking.getId())
                .with(jwt().jwt(j -> j.subject(owner.userId().toString())))).andExpect(status().isOk());
        return bookings.findByTenantIdAndId(owner.tenantId(), booking.getId()).orElseThrow();
    }

    private Owner carrier() {
        var registered = carriers.register(new RegisterCarrier("admin-" + UUID.randomUUID() + "@example.test",
                "motdepasse42", "Admin", "Pickup", null, "fr", "Pickup SARL", "Pickup"));
        tenants.approve(registered.tenantId(), "ODOO-" + UUID.randomUUID());
        return new Owner(registered.tenantId(), registered.userId());
    }

    private Booking pending(UUID tenantId, PickupMode mode, String snapshot, Money cod) {
        return pending(tenantId, mode, snapshot, cod, null);
    }

    private Booking pending(UUID tenantId, PickupMode mode, String snapshot, Money cod, Instant start) {
        var b = Booking.fromShipmentRequest(new Booking.NewBooking(BookingChannel.MARKETPLACE,
                        UUID.randomUUID(), tenantId, UUID.randomUUID(), UUID.randomUUID(), mode,
                        start, start == null ? null : start.plusSeconds(3600), null, null),
                new Booking.ShipmentRequestLink(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                        PaymentMode.ON_ACCOUNT, snapshot, cod), NOW);
        b.attachQuote(UUID.randomUUID(), Money.of("59.00", "MAD"), "{}", null);
        b.submit(NOW.plusSeconds(3600));
        return bookings.saveAndFlush(b);
    }

    private record Owner(UUID tenantId, UUID userId) {}
}
