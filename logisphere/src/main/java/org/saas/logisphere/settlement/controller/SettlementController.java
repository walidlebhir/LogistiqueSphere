package org.saas.logisphere.settlement.controller;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Contrôleur REST du module settlement (commissions et reversements aux transporteurs), sous {@code /api/v1/settlements}.
 * <p>
 * Reçoit les requêtes HTTP, valide les DTO d'entrée (Jakarta Validation), récupère l'utilisateur
 * depuis le JWT et délègue au service ({@code SettlementService}). Renvoie uniquement des DTO (records),
 * jamais une entité JPA. Aucun tenant_id envoyé par le client n'est cru sans vérification.
 */
@RestController
@RequestMapping("/api/v1/settlements")
class SettlementController {
}
