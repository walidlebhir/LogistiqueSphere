package org.saas.logisphere.fleet.service;

import org.saas.logisphere.fleet.dto.VehicleType;
import org.saas.logisphere.fleet.infrastructure.entity.Vehicle;
import org.saas.logisphere.fleet.infrastructure.repository.VehicleRepository;
import org.saas.logisphere.marketplace.dto.FleetCapabilities;
import org.saas.logisphere.marketplace.service.FleetCapabilitiesProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Capacités de flotte publiées sur la marketplace, <b>agrégées</b> par transporteur.
 * <p>
 * Le client voit « 3 fourgons, 1 camion frigorifique, charge maximale 12 t », jamais la liste des véhicules :
 * la spec 02 (§2) interdit d'exposer les véhicules du transporteur (immatriculation, agence, statut, documents).
 * Seuls les véhicules opérationnels aujourd'hui (disponibles ou en tournée, documents valides, non archivés)
 * sont comptés (RG-FLT-01) ; un véhicule en maintenance ou hors service n'est pas une capacité réelle.
 */
@Component
class FleetMarketplaceCapabilities implements FleetCapabilitiesProvider {

    private final VehicleRepository vehicles;
    private final Clock clock;

    FleetMarketplaceCapabilities(VehicleRepository vehicles, Clock clock) {
        this.vehicles = vehicles;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, FleetCapabilities> capabilitiesOf(Collection<UUID> tenantIds) {
        if (tenantIds == null || tenantIds.isEmpty()) {
            return Map.of();
        }
        LocalDate today = LocalDate.now(clock);
        return vehicles.findAllByTenantIdInAndArchivedAtIsNull(tenantIds).stream()
                .collect(Collectors.groupingBy(Vehicle::getTenantId)).entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> aggregate(e.getValue(), today)));
    }

    /** Agrège les véhicules d'un transporteur en capacités publiques (méthode pure, testée unitairement). */
    static FleetCapabilities aggregate(List<Vehicle> fleet, LocalDate today) {
        List<Vehicle> operational = fleet.stream().filter(v -> v.isOperationalOn(today)).toList();
        if (operational.isEmpty()) {
            return FleetCapabilities.empty();
        }
        // EnumMap : catégories dans l'ordre de l'énumération (moto, fourgon, camion, semi-remorque).
        Map<VehicleType, List<Vehicle>> byType = new EnumMap<>(VehicleType.class);
        operational.forEach(v -> byType.computeIfAbsent(v.getType(), t -> new ArrayList<>()).add(v));
        List<FleetCapabilities.VehicleCategory> categories = byType.entrySet().stream()
                .map(e -> new FleetCapabilities.VehicleCategory(e.getKey().name(), e.getValue().size(),
                        max(e.getValue().stream().map(Vehicle::getMaxWeightKg).toList())))
                .toList();
        TreeSet<String> equipment = operational.stream()
                .flatMap(v -> FleetJson.codes(v.getEquipment()).stream())
                .collect(Collectors.toCollection(TreeSet::new));
        return new FleetCapabilities(operational.size(), categories,
                max(operational.stream().map(Vehicle::getMaxWeightKg).toList()),
                max(operational.stream().map(Vehicle::getMaxVolumeM3).toList()),
                List.copyOf(equipment));
    }

    private static BigDecimal max(List<BigDecimal> values) {
        return values.stream().filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(null);
    }
}
