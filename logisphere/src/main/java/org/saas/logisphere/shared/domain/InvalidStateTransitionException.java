package org.saas.logisphere.shared.domain;

/** Changement d'état refusé par le cycle de vie de l'entité. */
public class InvalidStateTransitionException extends DomainException {

    public InvalidStateTransitionException(Enum<?> from, Enum<?> to) {
        super("Transition interdite pour " + from.getDeclaringClass().getSimpleName() + " : " + from + " -> " + to);
    }
}
