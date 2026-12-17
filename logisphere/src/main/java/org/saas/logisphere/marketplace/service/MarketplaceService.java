package org.saas.logisphere.marketplace.service;

import org.saas.logisphere.carrier.dto.CarrierProfile;
import org.saas.logisphere.carrier.dto.ZoneView;
import org.saas.logisphere.carrier.service.CarrierService;
import org.saas.logisphere.marketplace.dto.CarrierSearchCriteria;
import org.saas.logisphere.marketplace.dto.FleetCapabilities;
import org.saas.logisphere.marketplace.dto.PublicCarrierCard;
import org.saas.logisphere.marketplace.dto.PublicCarrierDetail;
import org.saas.logisphere.marketplace.dto.PublicOffer;
import org.saas.logisphere.marketplace.dto.PublicReview;
import org.saas.logisphere.marketplace.dto.PublicZone;
import org.saas.logisphere.marketplace.infrastructure.entity.OfferStatus;
import org.saas.logisphere.marketplace.infrastructure.entity.ServiceOffer;
import org.saas.logisphere.marketplace.infrastructure.repository.ServiceOfferRepository;
import org.saas.logisphere.shared.domain.NotFoundException;
import org.saas.logisphere.shared.web.PageResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Marketplace publique : liste, recherche et fiche des entreprises de livraison (spec 01 US-VIS-01 à 03,
 * spec 02 US-CLI-04, spec 03 pour le client professionnel).
 * <p>
 * Lecture seule et sans authentification : seules des données publiques sortent. Garde-fous :
 * <ul>
 *   <li>RG-VIS-01 : seuls les transporteurs {@code PUBLISHED} dont le tenant est actif sont visibles
 *   ({@link CarrierService#listListedOnMarketplace()}) ; sinon 404 sur la fiche ;</li>
 *   <li>seules les offres {@code PUBLISHED} sont montrées ;</li>
 *   <li>RG-VIS-02 : une zone exclue retire le transporteur d'une recherche par ville ;</li>
 *   <li>spec 02 §2 : pas de véhicule individuel, seulement des capacités agrégées ({@link FleetCapabilities}) ;</li>
 *   <li>seuls les avis APPROVED, sans identité du client.</li>
 * </ul>
 * Les capacités de flotte et les avis viennent de points d'extension implémentés par les modules fleet et review
 * (voir {@link FleetCapabilitiesProvider}) ; s'ils sont absents, la fiche reste disponible sans ces blocs.
 * <p>
 * Le filtrage se fait en mémoire : le nombre de transporteurs publiés reste faible (quelques centaines).
 * Au-delà, prévoir une requête SQL dédiée et le cache de RG-VIS-05.
 */
@Service
@Transactional(readOnly = true)
public class MarketplaceService {

    /** Nombre d'avis affichés sur la fiche publique. */
    static final int REVIEWS_ON_PROFILE = 20;

    private final CarrierService carriers;
    private final ServiceOfferRepository offers;
    private final ObjectProvider<FleetCapabilitiesProvider> fleet;
    private final ObjectProvider<PublicReviewsProvider> reviews;

    MarketplaceService(CarrierService carriers, ServiceOfferRepository offers,
                       ObjectProvider<FleetCapabilitiesProvider> fleet, ObjectProvider<PublicReviewsProvider> reviews) {
        this.carriers = carriers;
        this.offers = offers;
        this.fleet = fleet;
        this.reviews = reviews;
    }

    /**
     * Recherche paginée des transporteurs visibles (US-VIS-01/02).
     *
     * @param page numéro de page, à partir de 0
     * @param size taille de page, bornée à {@link PageResponse#MAX_SIZE}
     */
    public PageResponse<PublicCarrierCard> search(CarrierSearchCriteria criteria, int page, int size) {

        CarrierSearchCriteria c = criteria == null ? CarrierSearchCriteria.none() : criteria;
        List<CarrierProfile> listed = carriers.listListedOnMarketplace();
        List<UUID> tenantIds = listed.stream().map(CarrierProfile::tenantId).toList();
        Map<UUID, List<ZoneView>> zonesByTenant = carriers.publicCoverageZones(tenantIds);
        Map<UUID, List<PublicOffer>> offersByCarrier = publishedOffers(listed.stream().map(CarrierProfile::id).toList());
        Map<UUID, FleetCapabilities> fleetByTenant = fleetOf(tenantIds);

        List<PublicCarrierCard> matching = listed.stream()
                .map(p -> {
                    List<ZoneView> zones = zonesByTenant.getOrDefault(p.tenantId(), List.of());
                    List<PublicOffer> carrierOffers = offersByCarrier.getOrDefault(p.id(), List.of());
                    PublicCarrierCard card = card(p, zones, carrierOffers, fleetByTenant.get(p.tenantId()));
                    return CatalogMatcher.matches(card, p.description(), zones, carrierOffers, c) ? card : null;
                })
                .filter(Objects::nonNull)
                .sorted(CatalogMatcher.order(c.sort()))
                .toList();
        return page(matching, page, size);
    }

    /** Fiche publique d'un transporteur (US-VIS-03). 404 s'il n'est pas visible sur la marketplace. */
    public PublicCarrierDetail carrier(UUID carrierId) {
        CarrierProfile p = carriers.findListedOnMarketplace(carrierId)
                .orElseThrow(() -> new NotFoundException("Transporteur introuvable : " + carrierId));
        List<ZoneView> zones = carriers.publicCoverageZones(List.of(p.tenantId())).getOrDefault(p.tenantId(), List.of());
        List<PublicOffer> carrierOffers = publishedOffers(List.of(p.id())).getOrDefault(p.id(), List.of());
        FleetCapabilities capabilities = fleetOf(List.of(p.tenantId()))
                .getOrDefault(p.tenantId(), FleetCapabilities.empty());
        PublicReviewsProvider provider = reviews.getIfAvailable();
        List<PublicReview> approved = provider == null ? List.of() : provider.latestApproved(p.id(), REVIEWS_ON_PROFILE);
        return new PublicCarrierDetail(p.id(), p.legalName(), p.displayName(), p.logoUrl(), p.description(),
                p.publicEmail(), p.publicPhone(), p.openingHours(), p.terms(), p.ratingAvg(), p.ratingCount(),
                zones.stream().map(z -> new PublicZone(z.name(), z.countryCode(), z.region(), z.city(), z.excluded()))
                        .toList(),
                carrierOffers, capabilities, approved);
    }

    // ---------------------------------------------------------------- Interne

    private Map<UUID, List<PublicOffer>> publishedOffers(Collection<UUID> carrierIds) {
        if (carrierIds.isEmpty()) {
            return Map.of();
        }
        return offers.findAllByStatusAndCarrierIdInOrderByNameAsc(OfferStatus.PUBLISHED, carrierIds).stream()
                .collect(Collectors.groupingBy(ServiceOffer::getCarrierId,
                        Collectors.mapping(MarketplaceService::view, Collectors.toList())));
    }

    private Map<UUID, FleetCapabilities> fleetOf(Collection<UUID> tenantIds) {
        FleetCapabilitiesProvider provider = fleet.getIfAvailable();
        return provider == null || tenantIds.isEmpty() ? Map.of() : provider.capabilitiesOf(tenantIds);
    }

    /** Construit la carte publique : options et délais agrégés sur les offres publiées. */
    static PublicCarrierCard card(CarrierProfile p, List<ZoneView> zones, List<PublicOffer> offers,
                                  FleetCapabilities capabilities) {
        List<String> serviceTypes = offers.stream().map(PublicOffer::serviceType).distinct().sorted().toList();
        Integer minDays = offers.stream().map(PublicOffer::estimatedDaysMin).filter(Objects::nonNull)
                .min(Integer::compare).orElse(null);
        Integer maxDays = offers.stream().map(PublicOffer::estimatedDaysMax).filter(Objects::nonNull)
                .max(Integer::compare).orElse(null);
        List<String> vehicleTypes = capabilities == null ? List.of()
                : capabilities.categories().stream().map(FleetCapabilities.VehicleCategory::type).toList();
        return new PublicCarrierCard(p.id(), p.displayName(), p.logoUrl(), CatalogMatcher.summary(p.description()),
                p.ratingAvg(), p.ratingCount(), CatalogMatcher.servedPlaces(zones), serviceTypes,
                offers.stream().anyMatch(PublicOffer::homePickup), offers.stream().anyMatch(PublicOffer::relayDropoff),
                offers.stream().anyMatch(PublicOffer::codAllowed), minDays, maxDays, vehicleTypes, offers.size());
    }

    private static PublicOffer view(ServiceOffer o) {
        return new PublicOffer(o.getId(), o.getName(), o.getServiceType().name(), o.getTransportMode().name(),
                o.getScope().name(), o.getMaxWeightKg(), o.getMaxLengthCm(), o.isHomePickup(), o.isRelayDropoff(),
                o.isCodAllowed(), o.getEstimatedDaysMin(), o.getEstimatedDaysMax());
    }

    /** Découpe une liste déjà triée en page ({@code page} à partir de 0, taille bornée). */
    static <T> PageResponse<T> page(List<T> all, int page, int size) {
        int safeSize = PageResponse.clampSize(size);
        int safePage = Math.max(0, page);
        int from = (int) Math.min((long) safePage * safeSize, all.size());
        int to = Math.min(from + safeSize, all.size());
        int totalPages = (all.size() + safeSize - 1) / safeSize;
        return new PageResponse<>(all.subList(from, to), safePage, safeSize, all.size(), totalPages);
    }
}
