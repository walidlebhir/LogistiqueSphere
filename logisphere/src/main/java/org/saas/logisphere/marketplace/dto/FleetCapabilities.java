package org.saas.logisphere.marketplace.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Capacités de transport d'un transporteur, <b>agrégées</b> à partir de sa flotte (module fleet).
 * <p>
 * La spec 02 (§2) interdit d'exposer au client les véhicules internes du transporteur : on ne publie donc ni
 * immatriculation, ni libellé, ni agence, ni statut individuel, ni échéance de document. Seuls des totaux par
 * catégorie, la charge et le volume maximum d'un véhicule, et les équipements disponibles sont visibles.
 *
 * @param operationalVehicles nombre de véhicules en service (disponibles ou en tournée)
 * @param categories          répartition par type de véhicule
 * @param maxPayloadKg        charge utile du plus gros véhicule en service (kg)
 * @param maxVolumeM3         volume utile du plus gros véhicule en service (m³)
 * @param equipment           équipements présents sur au moins un véhicule (REFRIGERATED, TAIL_LIFT, ADR…)
 */
public record FleetCapabilities(int operationalVehicles, List<VehicleCategory> categories, BigDecimal maxPayloadKg,
                                BigDecimal maxVolumeM3, List<String> equipment) {

    /** Aucune information de flotte (module fleet absent ou flotte vide). */
    public static FleetCapabilities empty() {
        return new FleetCapabilities(0, List.of(), null, null, List.of());
    }

    /**
     * Total par catégorie de véhicule.
     *
     * @param type         MOTORBIKE, VAN, TRUCK ou SEMI_TRAILER
     * @param count        nombre de véhicules en service de ce type
     * @param maxPayloadKg charge utile maximale dans cette catégorie (kg)
     */
    public record VehicleCategory(String type, int count, BigDecimal maxPayloadKg) {
    }
}
