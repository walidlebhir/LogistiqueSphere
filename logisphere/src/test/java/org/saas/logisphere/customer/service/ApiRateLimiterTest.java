package org.saas.logisphere.customer.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ApiRateLimiterTest {

    @Test
    void limitsCallsPerKeyAndMinute() {
        ApiRateLimiter limiter = new ApiRateLimiter();
        UUID key = UUID.randomUUID();
        Instant t = Instant.parse("2026-12-16T10:00:10Z");

        assertThat(limiter.tryAcquire(key, 2, t)).isZero();
        assertThat(limiter.tryAcquire(key, 2, t)).isZero();
        assertThat(limiter.tryAcquire(key, 2, t)).isEqualTo(50); // attendre la minute suivante
        assertThat(limiter.tryAcquire(UUID.randomUUID(), 2, t)).isZero(); // autre clé indépendante
        assertThat(limiter.tryAcquire(key, 2, t.plusSeconds(60))).isZero(); // nouvelle fenêtre
    }
}
