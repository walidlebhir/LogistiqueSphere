package org.saas.logisphere.settlement.service;

import org.saas.logisphere.settlement.infrastructure.entity.OdooSyncStatus;
import org.saas.logisphere.settlement.infrastructure.repository.CommissionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Service métier du module settlement, appelé par le contrôleur et par les autres modules.
 * <p>
 * Pour chaque opération : ouvrir la transaction ({@code @Transactional}), vérifier côté serveur
 * l'appartenance au tenant et le rôle de l'appelant, charger les entités via les repositories,
 * appeler leurs méthodes métier, enregistrer, puis publier les événements ({@code ApplicationEventPublisher}).
 * Renvoie des DTO, jamais une entité JPA, aux contrôleurs et aux autres modules.
 */
@Service
@Transactional
public class SettlementService {

    private static final Logger log = LoggerFactory.getLogger(SettlementService.class);

    private final CommissionRepository commissions;

    SettlementService(CommissionRepository commissions) {
        this.commissions = commissions;
    }

    /**
     * Odoo a enregistré la commission (accusé de l'outbox) : statut de synchronisation ACKNOWLEDGED. Rejouable.
     * Une commission inconnue (supprimée entre-temps) est seulement journalisée : l'accusé Odoo ne doit pas
     * bloquer la file d'envoi.
     */
    public void acknowledgeCommission(UUID commissionId) {
        commissions.findById(commissionId).ifPresentOrElse(
                c -> c.markSyncStatus(OdooSyncStatus.ACKNOWLEDGED),
                () -> log.warn("Accusé Odoo pour une commission inconnue : {}", commissionId));
    }
}
