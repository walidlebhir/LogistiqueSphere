package org.saas.logisphere.tracking.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.time.Clock;
import java.time.Instant;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/** Rolling 60-second per-IP window, including misses and malformed inputs; bounded memory, single instance. */
@Component
public class PublicTrackingRateLimiter {
    private static final int MAX_IPS = 100_000;
    private final Clock clock;
    private final int limit;
    private final Map<String, ArrayDeque<Instant>> windows = new HashMap<>();
    private Instant sweepAt = Instant.MIN;

    PublicTrackingRateLimiter(Clock clock, @Value("${logisphere.tracking.public-requests-per-minute:20}") int limit) {
        if (limit < 1 || limit > 1000) throw new IllegalArgumentException("Tracking rate limit must be 1..1000");
        this.clock = clock;
        this.limit = limit;
    }
    /** Returns zero on admission, otherwise the Retry-After in whole seconds. */
    public synchronized long tryAcquire(String remoteAddress) {
        Instant now = clock.instant(), cutoff = now.minusSeconds(60);
        if (!now.isBefore(sweepAt)) {
            windows.values().removeIf(hits -> { prune(hits, cutoff); return hits.isEmpty(); });
            sweepAt = now.plusSeconds(60);
        }
        String ip = remoteAddress == null ? "unknown" : remoteAddress;
        var hits = windows.get(ip);
        if (hits == null) {
            // Deny new buckets under memory pressure rather than evicting and permitting enumeration.
            if (windows.size() >= MAX_IPS) return 60;
            hits = new ArrayDeque<>();
            windows.put(ip, hits);
        }
        prune(hits, cutoff);
        if (hits.size() >= limit) {
            long remaining = Duration.between(now, hits.getFirst().plusSeconds(60)).toMillis();
            return Math.max(1, Math.min(60, (remaining + 999) / 1000));
        }
        hits.addLast(now);
        return 0;
    }
    private static void prune(ArrayDeque<Instant> hits, Instant cutoff) {
        while (!hits.isEmpty() && !hits.getFirst().isAfter(cutoff)) hits.removeFirst();
    }
}
