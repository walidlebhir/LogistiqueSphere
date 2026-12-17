package org.saas.logisphere.shared.domain;

/** Ressource introuvable ou hors du périmètre autorisé de l'appelant (HTTP 404). */
public class NotFoundException extends DomainException {

    public NotFoundException(String message) {
        super(message);
    }
}
