package org.saas.logisphere.shipment.controller;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Contrôleur REST du module shipment (expéditions, colis, segments, preuves et incidents), sous {@code /api/v1/shipments}.
 * <p>
 * Reçoit les requêtes HTTP, valide les DTO d'entrée (Jakarta Validation), récupère l'utilisateur
 * depuis le JWT et délègue au service ({@code ShipmentService}). Renvoie uniquement des DTO (records),
 * jamais une entité JPA. Aucun tenant_id envoyé par le client n'est cru sans vérification.
 */
@RestController
@RequestMapping("/api/v1/shipments")
class ShipmentController {
}
