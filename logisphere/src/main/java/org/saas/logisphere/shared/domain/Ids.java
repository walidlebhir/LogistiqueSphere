package org.saas.logisphere.shared.domain;

import java.security.SecureRandom;
import java.util.UUID;

/**
 * Génère les identifiants de toutes les entités : UUID version 7 (triés dans le temps),
 * ce qui garde les index B-tree compacts. Une seule stratégie pour toute l'application.
 */
public final class Ids {

    private static final SecureRandom RANDOM = new SecureRandom();

    private Ids() {
    }

    public static UUID newId() {
        long timestamp = System.currentTimeMillis();
        long randA = RANDOM.nextLong();
        long randB = RANDOM.nextLong();
        long mostSigBits = (timestamp << 16) | 0x7000L | (randA & 0x0FFFL);
        long leastSigBits = (randB & 0x3FFF_FFFF_FFFF_FFFFL) | 0x8000_0000_0000_0000L;
        return new UUID(mostSigBits, leastSigBits);
    }
}
