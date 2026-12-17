package org.saas.logisphere.shared.domain;

/** Conflit avec l'état courant de la ressource : doublon, version périmée, opération incompatible (HTTP 409). */
public class ConflictException extends DomainException {

    public ConflictException(String message) {
        super(message);
    }

    public ConflictException(String code, String message) {
        super(code, message);
    }
}
