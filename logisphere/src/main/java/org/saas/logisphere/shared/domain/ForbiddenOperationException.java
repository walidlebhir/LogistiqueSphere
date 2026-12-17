package org.saas.logisphere.shared.domain;

/** L'appelant est authentifié mais n'a pas le droit d'effectuer cette action (HTTP 403). */
public class ForbiddenOperationException extends DomainException {

    public ForbiddenOperationException(String message) {
        super(message);
    }

    public ForbiddenOperationException(String code, String message) {
        super(code, message);
    }
}
