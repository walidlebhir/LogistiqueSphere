package org.saas.logisphere.shared.domain;

import java.util.Set;

/**
 * Énumération d'états avec transitions autorisées. Un état sans transition sortante est final :
 * un événement tardif ne peut pas le faire régresser.
 */
public interface LifecycleStatus<S extends Enum<S> & LifecycleStatus<S>> {

    Set<S> allowedTransitions();

    default boolean canTransitionTo(S target) {
        return allowedTransitions().contains(target);
    }

    default boolean isFinal() {
        return allowedTransitions().isEmpty();
    }

    /**
     * Vérifie la transition et renvoie le nouvel état. Rejouer le même état est accepté
     * (idempotence des événements rejoués).
     */
    static <S extends Enum<S> & LifecycleStatus<S>> S transition(S from, S to) {
        if (from == to) {
            return to;
        }
        if (!from.canTransitionTo(to)) {
            throw new InvalidStateTransitionException(from, to);
        }
        return to;
    }
}
