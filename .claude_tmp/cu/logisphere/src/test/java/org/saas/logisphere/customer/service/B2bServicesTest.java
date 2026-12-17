package org.saas.logisphere.customer.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.carrier.service.CarrierService;
import org.saas.logisphere.customer.dto.ApiKeyPrincipal;
import org.saas.logisphere.customer.dto.ApiScopes;
import org.saas.logisphere.customer.dto.ApiShipmentRequest;
import org.saas.logisphere.customer.dto.ManualShipmentRequest;
import org.saas.logisphere.customer.dto.CreatedApiKey;
import org.saas.logisphere.customer.infrastructure.entity.ApiKey;
import org.saas.logisphere.customer.infrastructure.entity.Customer;
import org.saas.logisphere.customer.infrastructure.entity.MembershipStatus;
import org.saas.logisphere.customer.infrastructure.entity.OrganizationRole;
import org.saas.logisphere.customer.infrastructure.entity.ShipmentImportBatch;
import org.saas.logisphere.customer.infrastructure.entity.ShipmentRequest;
import org.saas.logisphere.customer.infrastructure.repository.AddressRepository;
import org.saas.logisphere.customer.infrastructure.repository.ApiKeyRepository;
import org.saas.logisphere.customer.infrastructure.repository.CustomerOrganizationRepository;
import org.saas.logisphere.customer.infrastructure.repository.CustomerRepository;
import org.saas.logisphere.customer.infrastructure.repository.ShipmentImportBatchRepository;
import org.saas.logisphere.customer.infrastructure.repository.ShipmentRequestRepository;
import org.saas.logisphere.identity.service.IdentityService;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.ForbiddenOperationException;
import org.saas.logisphere.shared.domain.NotFoundException;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Services de l'espace client professionnel avec dépôts simulés (aucune base) : droits OWNER / MEMBER,
 * règle du dernier OWNER, import idempotent, clés d'API et idempotence de l'API.
 */
class B2bServicesTest {

    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final UUID ORG = UUID.randomUUID();

    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final CustomerOrganizationRepository organizations = mock(CustomerOrganizationRepository.class);
    private final AddressRepository addresses = mock(AddressRepository.class);
    private final ShipmentImportBatchRepository batches = mock(ShipmentImportBatchRepository.class);
    private final ShipmentRequestRepository requests = mock(ShipmentRequestRepository.class);
    private final ApiKeyRepository apiKeys = mock(ApiKeyRepository.class);
    private final IdentityService identity = mock(IdentityService.class);
    private final CarrierService carriers = mock(CarrierService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final OrganizationAccess access = new OrganizationAccess(customers);

    private final List<ShipmentRequest> savedRequests = new ArrayList<>();
    private final Map<String, ApiKey> keysByHash = new HashMap<>();

    private CustomerService customerService;
    private ShipmentImportService imports;
    private ApiKeyService apiKeyService;

    private Customer owner;
    private Customer member;

    @BeforeEach
    void setUp() {
        customerService = new CustomerService(customers, organizations, addresses, identity, access, events, CLOCK);
        imports = new ShipmentImportService(batches, requests, access, carriers, events, CLOCK);
        apiKeyService = new ApiKeyService(apiKeys, access, new ApiRateLimiter(), events, CLOCK);

        owner = register(OrganizationRole.OWNER);
        member = register(OrganizationRole.MEMBER);
        when(batches.save(any(ShipmentImportBatch.class))).thenAnswer(inv -> inv.getArgument(0));
        when(requests.save(any(ShipmentRequest.class))).thenAnswer(inv -> {
            savedRequests.add(inv.getArgument(0));
            return inv.getArgument(0);
        });
        when(apiKeys.save(any(ApiKey.class))).thenAnswer(inv -> {
            ApiKey key = inv.getArgument(0);
            keysByHash.put(key.getKeyHash(), key);
            return key;
        });
        when(apiKeys.findByKeyHash(anyString()))
                .thenAnswer(inv -> Optional.ofNullable(keysByHash.get(inv.<String>getArgument(0))));
        when(identity.findUser(any())).thenReturn(Optional.empty());
    }

    private Customer register(OrganizationRole role) {
        Customer c = Customer.businessMember(UUID.randomUUID(), ORG, role, false);
        when(customers.findByUserId(c.getUserId())).thenReturn(Optional.of(c));
        when(customers.findByOrganizationIdAndId(ORG, c.getId())).thenReturn(Optional.of(c));
        return c;
    }

    // ---------------------------------------------------------------- Droits

    @Test
    @DisplayName("Spec 03 §2 : un MEMBER ne gère ni les collaborateurs ni les clés d'API (403 OWNER_REQUIRED)")
    void memberCannotManageTeamOrKeys() {
        assertThatThrownBy(() -> customerService.removeMember(member.getUserId(), owner.getId()))
                .isInstanceOf(ForbiddenOperationException.class).extracting("code").isEqualTo("OWNER_REQUIRED");
        assertThatThrownBy(() -> apiKeyService.create(member.getUserId(), "ERP", List.of(ApiScopes.TRACKING_READ),
                null, null)).isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void individualAndRemovedMembersAreRejected() {
        Customer individual = Customer.individual(UUID.randomUUID(), false);
        when(customers.findByUserId(individual.getUserId())).thenReturn(Optional.of(individual));
        assertThatThrownBy(() -> access.requireBusinessMember(individual.getUserId()))
                .isInstanceOf(ForbiddenOperationException.class).extracting("code")
                .isEqualTo("BUSINESS_ACCOUNT_REQUIRED");

        member.removeFromOrganization(NOW);
        assertThatThrownBy(() -> imports.listRequests(member.getUserId(), null, null, null, 0, 20))
                .isInstanceOf(ForbiddenOperationException.class).extracting("code").isEqualTo("MEMBERSHIP_REVOKED");

        assertThatThrownBy(() -> access.requireCustomer(UUID.randomUUID())).isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("US-B2B-02 CA3 : le dernier OWNER ne peut être ni rétrogradé ni retiré")
    void lastOwnerIsProtected() {
        when(customers.countByOrganizationIdAndOrgRoleAndMembershipStatus(ORG, OrganizationRole.OWNER,
                MembershipStatus.ACTIVE)).thenReturn(1L);
        assertThatThrownBy(() -> customerService.changeMemberRole(owner.getUserId(), owner.getId(), "MEMBER"))
                .isInstanceOf(DomainException.class).extracting("code").isEqualTo("LAST_OWNER");
        assertThatThrownBy(() -> customerService.removeMember(owner.getUserId(), owner.getId()))
                .isInstanceOf(DomainException.class).extracting("code").isEqualTo("LAST_OWNER");

        // Avec deux OWNER, l'un peut être rétrogradé, puis un MEMBER peut être retiré.
        customerService.changeMemberRole(owner.getUserId(), member.getId(), "OWNER");
        when(customers.countByOrganizationIdAndOrgRoleAndMembershipStatus(ORG, OrganizationRole.OWNER,
                MembershipStatus.ACTIVE)).thenReturn(2L);
        var view = customerService.changeMemberRole(owner.getUserId(), member.getId(), "MEMBER");
        assertThat(view.organizationRole()).isEqualTo("MEMBER");
        var removed = customerService.removeMember(owner.getUserId(), member.getId());
        assertThat(removed.membershipStatus()).isEqualTo("REMOVED");
    }

    @Test
    void memberOfAnotherOrganizationIsNotFound() {
        assertThatThrownBy(() -> customerService.removeMember(owner.getUserId(), UUID.randomUUID()))
                .isInstanceOf(NotFoundException.class);
    }

    // ---------------------------------------------------------------- Import CSV (US-B2B-04)

    private static final String CSV = """
            reference_commande;destinataire;telephone;adresse;ville;code_postal;pays;poids_kg;contenu;montant_cod;devise
            CMD-1;Amina;0661234567;12 bd Zerktouni;Casablanca;20000;MA;2,5;Vêtements;450,00;MAD
            CMD-2;Karim;abc;3 rue Fès;Rabat;;MA;-1;Livres;;MAD
            CMD-1;Amina;0661234567;12 bd Zerktouni;Casablanca;20000;MA;2,5;Vêtements;450,00;MAD
            CMD-3;Salma;+212 600 00 00 03;Av. Hassan II;Tanger;;XX;1;Chaussures;;EUR
            CMD-4;Omar;0600000004;Rue 4;Agadir;;MA;1;Bijoux;;MAD
            """;

    @Test
    @DisplayName("US-B2B-04 CA2/CA5 : validation ligne par ligne et réimport sans doublon")
    void importValidatesRowsAndIsIdempotent() {
        when(requests.findExistingReferences(eq(ORG), anyCollection())).thenReturn(List.of("CMD-4"));

        var batch = imports.importCsv(member.getUserId(), "lot.csv", CSV, "CHEAPEST", null);

        assertThat(batch.createdRows()).isEqualTo(1);       // CMD-1
        assertThat(batch.duplicateRows()).isEqualTo(2);     // CMD-1 répété + CMD-4 déjà importé
        assertThat(batch.errorRows()).isEqualTo(2);         // CMD-2 et CMD-3
        assertThat(batch.totalRows()).isEqualTo(5);
        assertThat(batch.status()).isEqualTo("PARTIALLY_VALIDATED");
        assertThat(batch.errors()).extracting("line", "column")
                .contains(org.assertj.core.groups.Tuple.tuple(3, "telephone"),
                        org.assertj.core.groups.Tuple.tuple(3, "poids_kg"),
                        org.assertj.core.groups.Tuple.tuple(5, "pays"));
        assertThat(savedRequests).singleElement().satisfies(r -> {
            assertThat(r.getOrderReference()).isEqualTo("CMD-1");
            assertThat(r.getCodAmount()).isEqualByComparingTo("450.00");
            assertThat(r.getOrganizationId()).isEqualTo(ORG); // RG-B2B-01 : à l'organisation
        });
    }

    @Test
    void importRejectsMissingColumnsAndUnpublishedCarrier() {
        assertThatThrownBy(() -> imports.importCsv(owner.getUserId(), null, "destinataire;ville\nA;B\n", "CHEAPEST",
                null)).isInstanceOf(DomainException.class).extracting("code").isEqualTo("CSV_COLUMN_MISSING");

        UUID carrier = UUID.randomUUID();
        when(carriers.isPublishedCarrier(carrier)).thenReturn(false);
        assertThatThrownBy(() -> imports.importCsv(owner.getUserId(), null, CSV, "FIXED_CARRIER", carrier))
                .isInstanceOf(DomainException.class).extracting("code").isEqualTo("CARRIER_NOT_AVAILABLE");
        assertThatThrownBy(() -> imports.importCsv(owner.getUserId(), null, CSV, "FIXED_CARRIER", null))
                .isInstanceOf(DomainException.class).extracting("code").isEqualTo("CARRIER_SELECTION_INVALID");
    }

    @Test
    void templateHasAllColumns() {
        assertThat(imports.template().lines().findFirst().orElseThrow().split(";"))
                .containsExactlyElementsOf(ShipmentImportService.TEMPLATE_COLUMNS);
    }

    // ---------------------------------------------------------------- Clés d'API (US-B2B-07) et API (US-B2B-08)

    @Test
    @DisplayName("US-B2B-07 CA2 / RG-B2B-04 : seule l'empreinte est stockée ; une clé révoquée est refusée")
    void apiKeyIsHashedAndRevocable() {
        CreatedApiKey created = apiKeyService.create(owner.getUserId(), "ERP",
                List.of(ApiScopes.BOOKINGS_WRITE, ApiScopes.TRACKING_READ), null, 100);

        assertThat(created.secret()).startsWith(created.key().keyPrefix() + "_");
        ApiKey stored = keysByHash.values().iterator().next();
        assertThat(stored.getKeyHash()).isEqualTo(B2bRules.sha256(created.secret())).isNotEqualTo(created.secret());

        var ok = apiKeyService.authenticate(created.secret(), "GET", "/api/v1/integration/me");
        assertThat(ok.succeeded()).isTrue();
        assertThat(ok.principal().organizationId()).isEqualTo(ORG);
        assertThat(ok.principal().scopes()).containsExactlyInAnyOrder("bookings:write", "tracking:read");
        verify(apiKeys).recordCall(eq(stored.getId()), eq(NOW));

        assertThat(apiKeyService.authenticate("lsk_inconnue", "GET", "/").failureCode()).isEqualTo("INVALID_API_KEY");
        assertThat(apiKeyService.authenticate(null, "GET", "/").succeeded()).isFalse();

        when(apiKeys.findByOrganizationIdAndId(ORG, stored.getId())).thenReturn(Optional.of(stored));
        apiKeyService.revoke(owner.getUserId(), stored.getId());
        assertThat(apiKeyService.authenticate(created.secret(), "GET", "/").failureCode())
                .isEqualTo("INVALID_API_KEY");
    }

    @Test
    void apiKeyRateLimitIsEnforced() {
        CreatedApiKey created = apiKeyService.create(owner.getUserId(), "ERP", List.of(ApiScopes.TRACKING_READ),
                null, 1);
        assertThat(apiKeyService.authenticate(created.secret(), "GET", "/").succeeded()).isTrue();
        var limited = apiKeyService.authenticate(created.secret(), "GET", "/");
        assertThat(limited.failureCode()).isEqualTo("RATE_LIMITED");
        assertThat(limited.retryAfterSeconds()).isPositive();
    }

    @Test
    void unknownScopesAreRefused() {
        assertThatThrownBy(() -> apiKeyService.create(owner.getUserId(), "ERP", List.of("admin:all"), null, null))
                .isInstanceOf(DomainException.class).extracting("code").isEqualTo("API_SCOPE_UNKNOWN");
    }

    @Test
    @DisplayName("US-B2B-08 / RG-TR-40 : même Idempotency-Key → même demande, sans doublon")
    void apiCreationIsIdempotent() {
        ApiKeyPrincipal caller = new ApiKeyPrincipal(UUID.randomUUID(), ORG, Set.of(ApiScopes.BOOKINGS_WRITE));
        when(requests.findByOrganizationIdAndIdempotencyKey(ORG, "key-1")).thenReturn(Optional.empty());
        when(requests.findByOrganizationIdAndOrderReference(ORG, "WEB-1")).thenReturn(Optional.empty());

        var first = imports.createFromApi(caller, "key-1", apiBody("WEB-1"));
        assertThat(first.created()).isTrue();
        assertThat(first.request().source()).isEqualTo("API");

        when(requests.findByOrganizationIdAndIdempotencyKey(ORG, "key-1")).thenReturn(Optional.of(savedRequests.get(0)));
        var replay = imports.createFromApi(caller, "key-1", apiBody("WEB-1"));
        assertThat(replay.created()).isFalse();
        assertThat(replay.request().id()).isEqualTo(first.request().id());
        assertThat(savedRequests).hasSize(1);

        assertThatThrownBy(() -> imports.createFromApi(caller, "key-1", apiBody("WEB-2")))
                .isInstanceOf(DomainException.class).extracting("code").isEqualTo("IDEMPOTENCY_KEY_REUSED");
        assertThatThrownBy(() -> imports.createFromApi(caller, null, apiBody("WEB-3")))
                .isInstanceOf(DomainException.class).extracting("code").isEqualTo("IDEMPOTENCY_KEY_REQUIRED");
    }

    @Test
    void apiScopesAreChecked() {
        ApiKeyPrincipal readOnly = new ApiKeyPrincipal(UUID.randomUUID(), ORG, Set.of(ApiScopes.TRACKING_READ));
        assertThatThrownBy(() -> imports.createFromApi(readOnly, "k", apiBody("WEB-9")))
                .isInstanceOf(ForbiddenOperationException.class).extracting("code").isEqualTo("API_SCOPE_MISSING");
        verify(requests, never()).save(any());

        ApiKeyPrincipal writeOnly = new ApiKeyPrincipal(UUID.randomUUID(), ORG, Set.of(ApiScopes.BOOKINGS_WRITE));
        assertThatThrownBy(() -> imports.findForApi(writeOnly, "WEB-1")).isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void duplicateOrderReferenceWithoutSameKeyIsAConflict() {
        ApiKeyPrincipal caller = new ApiKeyPrincipal(UUID.randomUUID(), ORG, Set.of(ApiScopes.BOOKINGS_WRITE));
        when(requests.findByOrganizationIdAndIdempotencyKey(ORG, "key-2")).thenReturn(Optional.empty());
        ShipmentRequest existing = ShipmentRequest.create(
                new ShipmentRequest.Origin(ORG, org.saas.logisphere.customer.infrastructure.entity.ImportSource.CSV,
                        null, null, null, null),
                new ShipmentRequest.Details("WEB-1", "A", "0600000000", "Rue", "Casablanca", null, "MA",
                        BigDecimal.ONE, null, null, null, "X", null, null, "MAD",
                        org.saas.logisphere.customer.infrastructure.entity.CarrierStrategy.CHEAPEST, null));
        when(requests.findByOrganizationIdAndOrderReference(ORG, "WEB-1")).thenReturn(Optional.of(existing));
        assertThatThrownBy(() -> imports.createFromApi(caller, "key-2", apiBody("WEB-1")))
                .isInstanceOf(ConflictException.class).extracting("code").isEqualTo("DUPLICATE_ORDER_REFERENCE");
    }

    // ---------------------------------------------------------------- Expédition unitaire

    @Test
    @DisplayName("Un seul colis : canal MANUAL, référence générée si absente, doublon de référence refusé")
    void manualShipmentCreatesOneReadyRequest() {
        when(requests.findByOrganizationIdAndOrderReference(any(), anyString())).thenReturn(Optional.empty());
        var created = imports.createManual(member.getUserId(), manualBody(null, "0661234567"));
        assertThat(created.source()).isEqualTo("MANUAL");
        assertThat(created.status()).isEqualTo("READY");
        assertThat(created.orderReference()).matches("EXP-261216-[0-9A-F]{6}");
        assertThat(created.codAmount()).isEqualByComparingTo("250.00");

        when(requests.findByOrganizationIdAndOrderReference(ORG, "CMD-77")).thenReturn(Optional.of(savedRequests.get(0)));
        assertThatThrownBy(() -> imports.createManual(member.getUserId(), manualBody("CMD-77", "0661234567")))
                .isInstanceOf(ConflictException.class).extracting("code").isEqualTo("DUPLICATE_ORDER_REFERENCE");
    }

    @Test
    void manualShipmentValidatesPhoneAndAccess() {
        when(requests.findByOrganizationIdAndOrderReference(any(), anyString())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> imports.createManual(member.getUserId(), manualBody("CMD-1", "12")))
                .isInstanceOf(DomainException.class).extracting("code").isEqualTo("INVALID_PHONE");
        // Compte sans profil client (ex. transporteur) : 404, comme les autres écrans de l'espace pro.
        assertThatThrownBy(() -> imports.createManual(UUID.randomUUID(), manualBody("CMD-2", "0661234567")))
                .isInstanceOf(org.saas.logisphere.shared.domain.NotFoundException.class);
        member.removeFromOrganization(NOW);
        assertThatThrownBy(() -> imports.createManual(member.getUserId(), manualBody("CMD-3", "0661234567")))
                .isInstanceOf(ForbiddenOperationException.class).extracting("code").isEqualTo("MEMBERSHIP_REVOKED");
        verify(requests, never()).save(any());
    }

    @Test
    void manualShipmentCanSaveTheRecipientOnce() {
        RecipientService recipientService = new RecipientService(addresses, access, events, CLOCK);
        ManualShipmentService manual = new ManualShipmentService(imports, recipientService);
        when(requests.findByOrganizationIdAndOrderReference(any(), anyString())).thenReturn(Optional.empty());
        when(addresses.existsByOrganizationIdAndDedupKeyAndArchivedAtIsNull(any(), anyString())).thenReturn(false, true);
        when(addresses.save(any())).thenAnswer(inv -> inv.getArgument(0));
        ManualShipmentRequest body = new ManualShipmentRequest(null, "Amina", "0661234567", "12 bd Zerktouni",
                "Casablanca", null, "MA", BigDecimal.ONE, null, null, null, "Livres", null, null, null, null, true);
        manual.create(owner.getUserId(), body);
        manual.create(owner.getUserId(), body);
        verify(addresses, org.mockito.Mockito.times(1)).save(any());
        assertThat(savedRequests).hasSize(2);
    }

    private static ManualShipmentRequest manualBody(String reference, String phone) {
        return new ManualShipmentRequest(reference, "Amina El Fassi", phone, "12 bd Zerktouni", "Casablanca", "20000",
                "MA", new BigDecimal("2.5"), null, null, null, "Vêtements", new BigDecimal("250.00"),
                new BigDecimal("250.00"), "MAD", null, false);
    }

    // ---------------------------------------------------------------- Pilotage (US-B2B-11)

    @Test
    void dashboardPeriodIsBounded() {
        B2bDashboardService dashboard = new B2bDashboardService(requests, batches, access, events, CLOCK);
        var defaultPeriod = dashboard.period(null, null);
        assertThat(defaultPeriod.to()).isEqualTo(LocalDate.of(2026, 12, 16));
        assertThat(defaultPeriod.from()).isEqualTo(LocalDate.of(2026, 11, 17));
        assertThatThrownBy(() -> dashboard.period(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 1)))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> dashboard.period(LocalDate.of(2024, 1, 1), LocalDate.of(2026, 1, 1)))
                .isInstanceOf(DomainException.class);
    }

    @Test
    @DisplayName("RG-TR-30 : les montants COD sont sommés par devise, jamais mélangés")
    void codSumsArePerCurrency() {
        var list = List.of(request("A", "100.00", "MAD"), request("B", "50.50", "MAD"), request("C", "20.00", "EUR"));
        var sums = B2bDashboardService.sumByCurrency(list, ShipmentRequest::getCodAmount);
        assertThat(sums).extracting("currency").containsExactly("EUR", "MAD");
        assertThat(sums.get(1).amount()).isEqualByComparingTo("150.50");
        assertThat(sums.get(1).count()).isEqualTo(2);
    }

    private static ShipmentRequest request(String ref, String cod, String currency) {
        return ShipmentRequest.create(
                new ShipmentRequest.Origin(ORG, org.saas.logisphere.customer.infrastructure.entity.ImportSource.API,
                        null, null, null, null),
                new ShipmentRequest.Details(ref, "A", "0600000000", "Rue", "Casablanca", null, "MA",
                        BigDecimal.ONE, null, null, null, "X", null, new BigDecimal(cod), currency,
                        org.saas.logisphere.customer.infrastructure.entity.CarrierStrategy.CHEAPEST, null));
    }

    private static ApiShipmentRequest apiBody(String reference) {
        return new ApiShipmentRequest(reference, "Amina", "0661234567", "12 bd Zerktouni", "Casablanca", "20000",
                "MA", new BigDecimal("1.200"), null, null, null, "Cosmétiques", new BigDecimal("300.00"),
                new BigDecimal("300.00"), "MAD", null);
    }
}
