package org.saas.logisphere.externalintegration.service;

import org.springframework.stereotype.Service;

/**
 * Service métier du module externalintegration, appelé par le contrôleur et par les autres modules.
 * <p>
 * Pour chaque opération : ouvrir la transaction ({@code @Transactional}), vérifier côté serveur
 * l'appartenance au tenant et le rôle de l'appelant, charger les entités via les repositories,
 * appeler leurs méthodes métier, enregistrer, puis publier les événements ({@code ApplicationEventPublisher}).
 * Renvoie des DTO, jamais une entité JPA, aux contrôleurs et aux autres modules.
 */
@Service
public class ExternalIntegrationService {
}
