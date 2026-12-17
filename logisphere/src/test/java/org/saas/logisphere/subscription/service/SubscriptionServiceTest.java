package org.saas.logisphere.subscription.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.NotFoundException;
import org.saas.logisphere.subscription.dto.ApplyEntitlements;
import org.saas.logisphere.subscription.dto.EntitlementSyncResult;
import org.saas.logisphere.subscription.dto.EntitlementsUpdated;
import org.saas.logisphere.subscription.dto.QuotaUsageView;
import org.saas.logisphere.subscription.infrastructure.entity.EntitlementStatus;
import org.saas.logisphere.subscription.infrastructure.entity.SubscriptionEntitlement;
import org.saas.logisphere.subscription.infrastructure.entity.UsageCounter;
import org.saas.logisphere.subscription.infrastructure.entity.UsageMetric;
import org.saas.logisphere.subscription.infrastructure.repository.SubscriptionEntitlementRepository;
import org.saas.logisphere.subscription.infrastructure.repository.UsageCounterRepository;
import org.saas.logisphere.tenant.service.TenantService;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Réception des droits Odoo et lecture de la consommation (spéc. 12 US-LFA-07 / US-LFA-11, spéc. 15 US-SYS-02). */
class SubscriptionServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

    private final UsageCounterRepository counters = mock(UsageCounterRepository.class);
    private final SubscriptionEntitlementRepository entitlements = mock(SubscriptionEntitlementRepository.class);
    private final TenantService tenants = mock(TenantService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final SubscriptionService service = new SubscriptionService(counters, entitlements, tenants, events,
            Clock.fixed(NOW, ZoneOffset.UTC));
    private final UUID tenant = UUID.randomUUID();

    @BeforeEach
    void saveReturnsArgument() {
        when(entitlements.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    @DisplayName("US-LFA-07 : une version plus récente est appliquée et publiée")
    void newerVersionIsApplied() {
        when(entitlements.findFirstByTenantIdOrderByEntitlementVersionDesc(tenant))
                .thenReturn(Optional.of(stored(4, "{\"vehicles\": 5}")));
        UsageCounter vehicles = UsageCounter.open(tenant, UsageMetric.VEHICLES, LocalDate.of(2000, 1, 1),
                LocalDate.of(9999, 12, 31), 5L);
        when(counters.findAllByTenantIdAndPeriodEndGreaterThanEqualOrderByMetric(any(), any()))
                .thenReturn(List.of(vehicles));

        EntitlementSyncResult result = service.applyEntitlements(tenant, command(5, Map.of("vehicles", 20L)));

        assertThat(result.outcome()).isEqualTo(EntitlementSyncResult.APPLIED);
        assertThat(result.currentVersion()).isEqualTo(5);
        assertThat(vehicles.getLimitValue()).isEqualTo(20L);
        verify(entitlements).save(any());
        verify(events).publishEvent(new EntitlementsUpdated(tenant, "PRO", 5, NOW));
    }

    @Test
    @DisplayName("US-SYS-02 : la version 4 reçue après la version 5 est ignorée")
    void staleVersionIsIgnored() {
        when(entitlements.findFirstByTenantIdOrderByEntitlementVersionDesc(tenant))
                .thenReturn(Optional.of(stored(5, "{}")));

        EntitlementSyncResult result = service.applyEntitlements(tenant, command(4, Map.of()));

        assertThat(result.outcome()).isEqualTo(EntitlementSyncResult.STALE_IGNORED);
        assertThat(result.currentVersion()).isEqualTo(5);
        verify(entitlements, never()).save(any());
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    @DisplayName("RG-LFA-02 : la même version rejouée est sans effet")
    void sameVersionIsIdempotent() {
        when(entitlements.findFirstByTenantIdOrderByEntitlementVersionDesc(tenant))
                .thenReturn(Optional.of(stored(5, "{}")));

        EntitlementSyncResult result = service.applyEntitlements(tenant, command(5, Map.of()));

        assertThat(result.outcome()).isEqualTo(EntitlementSyncResult.ALREADY_APPLIED);
        verify(entitlements, never()).save(any());
    }

    @Test
    void unknownQuotaOrStatusIsRejected() {
        when(entitlements.findFirstByTenantIdOrderByEntitlementVersionDesc(tenant)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.applyEntitlements(tenant, command(1, Map.of("camions", 3L))))
                .isInstanceOf(DomainException.class).hasMessageContaining("camions");
        ApplyEntitlements badStatus = new ApplyEntitlements(1, "SUB-1", "PRO", "GRATUIT", Map.of(), Map.of(),
                NOW, null, null);
        assertThatThrownBy(() -> service.applyEntitlements(tenant, badStatus)).isInstanceOf(DomainException.class);
    }

    @Test
    void unknownTenantIsNotFound() {
        doThrow(new NotFoundException("Introuvable")).when(tenants).requireExists(tenant);
        assertThatThrownBy(() -> service.applyEntitlements(tenant, command(1, Map.of())))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("US-LFA-11 : la consommation liste les 5 métriques avec les limites du plan")
    void usageListsAllMetrics() {
        when(entitlements.findFirstByTenantIdOrderByEntitlementVersionDesc(tenant))
                .thenReturn(Optional.of(stored(3, "{\"vehicles\": 10, \"shipments_monthly\": 500}")));
        UsageCounter vehicles = UsageCounter.open(tenant, UsageMetric.VEHICLES, LocalDate.of(2000, 1, 1),
                LocalDate.of(9999, 12, 31), 10L);
        vehicles.consume(4);
        when(counters.findByTenantIdAndMetricAndPeriodStart(any(), any(), any())).thenReturn(Optional.empty());
        when(counters.findByTenantIdAndMetricAndPeriodStart(tenant, UsageMetric.VEHICLES, LocalDate.of(2000, 1, 1)))
                .thenReturn(Optional.of(vehicles));

        var usage = service.usageForOdoo(tenant);

        assertThat(usage.planCode()).isEqualTo("PRO");
        assertThat(usage.entitlementVersion()).isEqualTo(3);
        assertThat(usage.quotas()).extracting(QuotaUsageView::metric)
                .containsExactly("USERS", "VEHICLES", "SHIPMENTS", "API_CALLS", "AI_TOKENS");
        QuotaUsageView v = usage.quotas().get(1);
        assertThat(v.used()).isEqualTo(4);
        assertThat(v.limit()).isEqualTo(10L);
        assertThat(v.percentUsed()).isEqualTo(40);
        assertThat(usage.quotas().get(2).limit()).isEqualTo(500L);
        assertThat(usage.quotas().get(2).periodStart()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(usage.quotas().get(0).limit()).isNull();
    }

    private ApplyEntitlements command(int version, Map<String, Long> quotas) {
        return new ApplyEntitlements(version, "SUB/2026/0001", "PRO", "ACTIVE", Map.of("ai_assistant", true), quotas,
                NOW.minusSeconds(3600), null, null);
    }

    private SubscriptionEntitlement stored(int version, String quotas) {
        return SubscriptionEntitlement.fromOdoo(tenant, "SUB/2026/0001", "PRO", version, "{}", quotas,
                NOW.minusSeconds(86_400), null, null, EntitlementStatus.ACTIVE, NOW);
    }
}
