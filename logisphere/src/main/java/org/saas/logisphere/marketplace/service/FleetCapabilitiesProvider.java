package org.saas.logisphere.marketplace.service;

import org.saas.logisphere.marketplace.dto.FleetCapabilities;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Point d'extension implémenté par le module fleet : capacités agrégées de la flotte de chaque transporteur.
 * <p>
 * Inversion de dépendance : la marketplace ne peut pas appeler directement le module fleet, car celui-ci dépend
 * (via shipment → booking → pricing) de la marketplace ; un appel direct créerait un cycle entre modules.
 * Le module fleet implémente donc cette interface et la marketplace la reçoit par injection.
 */
public interface FleetCapabilitiesProvider {

    /**
     * Capacités agrégées par tenant (aucune donnée individuelle de véhicule).
     * Un tenant sans véhicule en service peut être absent de la map.
     */
    Map<UUID, FleetCapabilities> capabilitiesOf(Collection<UUID> tenantIds);
}
