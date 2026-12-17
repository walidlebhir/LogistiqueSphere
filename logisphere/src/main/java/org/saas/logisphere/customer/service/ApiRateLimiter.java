package org.saas.logisphere.customer.service;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limite de débit par clé d'API (US-B2B-07 CA3) : fenêtre fixe d'une minute, en mémoire.
 * <p>
 * Suffisant pour une instance ; avec plusieurs instances, remplacer par un compteur partagé (Redis, passerelle).
 */
@Component
class ApiRateLimiter {

    private record Window(long minute, int count) {
    }

    private final Map<UUID, Window> windows = new ConcurrentHashMap<>();

    /**
     * Réserve un appel pour la clé.
     *
     * @return 0 si l'appel est autorisé, sinon le nombre de secondes à attendre (en-tête {@code Retry-After})
     */
    long tryAcquire(UUID keyId, int limitPerMinute, Instant now) {
        long minute = now.getEpochSecond() / 60;
        Window updated = windows.compute(keyId, (id, w) ->
                w == null || w.minute() != minute ? new Window(minute, 1) : new Window(minute, w.count() + 1));
        if (updated.count() <= limitPerMinute) {
            return 0;
        }
        return Math.max(1, (minute + 1) * 60 - now.getEpochSecond());
    }
}
