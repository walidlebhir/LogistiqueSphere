package org.saas.logisphere.subscription.infrastructure.entity;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SubscriptionTest {

    private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");

    @Test
    void quotaIsEnforced() {
        UsageCounter counter = UsageCounter.open(UUID.randomUUID(), UsageMetric.VEHICLES,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), 2L);
        counter.consume(2);
        assertThatThrownBy(() -> counter.consume(1)).isInstanceOf(QuotaExceededException.class);
        assertThat(counter.getUsedValue()).isEqualTo(2);
    }

    @Test
    void olderEntitlementVersionDoesNotSupersedeNewerOne() {
        UUID tenant = UUID.randomUUID();
        SubscriptionEntitlement v2 = entitlement(tenant, 2, EntitlementStatus.ACTIVE, null);
        SubscriptionEntitlement v1 = entitlement(tenant, 1, EntitlementStatus.ACTIVE, null);
        assertThat(v1.supersedes(v2)).isFalse();
        assertThat(v2.supersedes(v1)).isTrue();
    }

    @Test
    void pastDueKeepsAccessOnlyDuringGracePeriod() {
        SubscriptionEntitlement pastDue = entitlement(UUID.randomUUID(), 3, EntitlementStatus.PAST_DUE,
                NOW.plusSeconds(86_400));
        assertThat(pastDue.grantsAccessAt(NOW)).isTrue();
        assertThat(pastDue.grantsAccessAt(NOW.plusSeconds(90_000))).isFalse();
    }

    private SubscriptionEntitlement entitlement(UUID tenant, int version, EntitlementStatus status, Instant grace) {
        return SubscriptionEntitlement.fromOdoo(tenant, "SUB-1", "PRO", version, "{}", "{}",
                NOW.minusSeconds(3600), null, grace, status, NOW);
    }
}
