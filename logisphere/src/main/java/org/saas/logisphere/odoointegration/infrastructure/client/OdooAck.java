package org.saas.logisphere.odoointegration.infrastructure.client;

import tools.jackson.databind.JsonNode;

/**
 * Accusé de réception d'Odoo. {@code duplicate} : l'événement avait déjà été traité (renvoi après une coupure),
 * Odoo renvoie alors le même {@code result} que la première fois.
 */
public record OdooAck(boolean duplicate, JsonNode result) {

    /** Champ texte du résultat (ex. {@code odooTicketId}), {@code null} s'il est absent. */
    public String text(String field) {
        JsonNode node = result == null ? null : result.get(field);
        return node == null || node.isNull() ? null : node.asString();
    }
}
