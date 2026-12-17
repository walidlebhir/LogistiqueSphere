package org.saas.logisphere.marketplace.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.carrier.dto.CarrierProfile;
import org.saas.logisphere.carrier.dto.ZoneView;
import org.saas.logisphere.carrier.service.CarrierService;
import org.saas.logisphere.marketplace.dto.CarrierSearchCriteria;
import org.saas.logisphere.marketplace.dto.CatalogSort;
import org.saas.logisphere.marketplace.dto.FleetCapabilities;
import org.saas.logisphere.marketplace.dto.PublicCarrierCard;
import org.saas.logisphere.marketplace.dto.PublicCarrierDetail;
import org.saas.logisphere.marketplace.dto.PublicReview;
import org.saas.logisphere.marketplace.infrastructure.entity.OfferScope;
import org.saas.logisphere.marketplace.infrastructure.entity.ServiceOffer;
import org.saas.logisphere.marketplace.infrastructure.entity.ServiceType;
import org.saas.logisphere.marketplace.infrastructure.repository.ServiceOfferRepository;
import org.saas.logisphere.shared.domain.NotFoundException;
import org.saas.logisphere.shared.domain.TransportMode;
import org.saas.logisphere.shared.web.PageResponse;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Marketplace publique : liste, recherche et fiche d'un transporteur (spec 01 US-VIS-01 à 03). */
class MarketplaceServiceTest {

    private final CarrierService carriers = mock(CarrierService.class);
    private final ServiceOfferRepository offers = mock(ServiceOfferRepository.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<FleetCapabilitiesProvider> fleetProvider = mock(ObjectProvider.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<PublicReviewsProvider> reviewsProvider = mock(ObjectProvider.class);
    private final MarketplaceService service = new MarketplaceService(carriers, offers, fleetProvider, reviewsProvider);

    private final CarrierProfile atlas = profile("Atlas Express", "4.50", 12);
    private final CarrierProfile badr = profile("Badr Logistique", "4.80", 5);

    private static CarrierProfile profile(String name, String rating, int count) {
        return new CarrierProfile(UUID.randomUUID(), UUID.randomUUID(), name + " SARL", name, "Messagerie " + name,
                null, "contact@test.ma", "+212500000000", List.of(), "CG", new BigDecimal(rating), count, "PUBLISHED");
    }

    private static ServiceOffer offer(CarrierProfile carrier, ServiceType type, boolean homePickup, boolean cod) {
        ServiceOffer o = ServiceOffer.draft(carrier.tenantId(), carrier.id(), "Offre " + type, type,
                TransportMode.ROAD, OfferScope.NATIONAL);
        o.defineOptions(homePickup, false, cod);
        o.defineTransitTime(1, 3);
        o.submitForValidation();
        o.publish();
        return o;
    }

    private static ZoneView zone(String city, boolean excluded) {
        return new ZoneView(UUID.randomUUID(), city, "MA", null, city, List.of(), excluded);
    }

    private void givenCatalog() {
        when(carriers.listListedOnMarketplace()).thenReturn(List.of(atlas, badr));
        when(carriers.publicCoverageZones(anyCollection())).thenReturn(Map.of(
                atlas.tenantId(), List.of(zone("Casablanca", false), zone("Rabat", false)),
                badr.tenantId(), List.of(zone("Rabat", false), zone("Casablanca", true))));
        when(offers.findAllByStatusAndCarrierIdInOrderByNameAsc(any(), anyCollection())).thenReturn(List.of(
                offer(atlas, ServiceType.EXPRESS, true, false), offer(badr, ServiceType.FREIGHT, false, true)));
    }

    @Test
    @DisplayName("Sans critère : tous les transporteurs listés (RG-VIS-01 appliquée par CarrierService), triés par note")
    void listsVisibleCarriersByRating() {
        givenCatalog();
        FleetCapabilitiesProvider fleet = ids -> Map.of(atlas.tenantId(), new FleetCapabilities(3,
                List.of(new FleetCapabilities.VehicleCategory("VAN", 2, new BigDecimal("1500")),
                        new FleetCapabilities.VehicleCategory("TRUCK", 1, new BigDecimal("12000"))),
                new BigDecimal("12000"), new BigDecimal("45"), List.of("REFRIGERATED")));
        when(fleetProvider.getIfAvailable()).thenReturn(fleet);

        PageResponse<PublicCarrierCard> page = service.search(CarrierSearchCriteria.none(), 0, 20);

        assertThat(page.totalElements()).isEqualTo(2);
        assertThat(page.content()).extracting(PublicCarrierCard::displayName)
                .containsExactly("Badr Logistique", "Atlas Express");
        PublicCarrierCard atlasCard = page.content().get(1);
        assertThat(atlasCard.serviceTypes()).containsExactly("EXPRESS");
        assertThat(atlasCard.homePickup()).isTrue();
        assertThat(atlasCard.cities()).containsExactly("Casablanca", "Rabat");
        assertThat(atlasCard.vehicleTypes()).containsExactly("VAN", "TRUCK");
        assertThat(page.content().get(0).vehicleTypes()).isEmpty();
    }

    @Test
    @DisplayName("Recherche par ville : la zone exclue de Badr le retire de Casablanca (RG-VIS-02)")
    void searchByCityRespectsExcludedZones() {
        givenCatalog();
        PageResponse<PublicCarrierCard> page = service.search(new CarrierSearchCriteria(null, "casablanca", null,
                null, null, null, null, CatalogSort.NAME), 0, 20);
        assertThat(page.content()).extracting(PublicCarrierCard::displayName).containsExactly("Atlas Express");

        PageResponse<PublicCarrierCard> cod = service.search(new CarrierSearchCriteria(null, "Rabat", null,
                null, null, true, null, CatalogSort.NAME), 0, 20);
        assertThat(cod.content()).extracting(PublicCarrierCard::displayName).containsExactly("Badr Logistique");
    }

    @Test
    @DisplayName("Pagination bornée et stable")
    void pagination() {
        givenCatalog();
        PageResponse<PublicCarrierCard> second = service.search(CarrierSearchCriteria.none(), 1, 1);
        assertThat(second.content()).extracting(PublicCarrierCard::displayName).containsExactly("Atlas Express");
        assertThat(second.totalPages()).isEqualTo(2);
        assertThat(service.search(CarrierSearchCriteria.none(), 5, 1).content()).isEmpty();
        assertThat(service.search(CarrierSearchCriteria.none(), 0, 1000).size()).isEqualTo(PageResponse.MAX_SIZE);
    }

    @Test
    @DisplayName("Fiche publique : offres, zones, flotte agrégée et avis approuvés")
    void detail() {
        givenCatalog();
        when(carriers.findListedOnMarketplace(atlas.id())).thenReturn(Optional.of(atlas));
        PublicReview review = new PublicReview(5, "Rapide", "Merci", Instant.parse("2026-12-01T10:00:00Z"));
        when(reviewsProvider.getIfAvailable()).thenReturn((carrierId, limit) -> List.of(review));
        when(fleetProvider.getIfAvailable()).thenReturn(null);

        PublicCarrierDetail detail = service.carrier(atlas.id());

        assertThat(detail.displayName()).isEqualTo("Atlas Express");
        assertThat(detail.offers()).hasSize(1).first().satisfies(o -> assertThat(o.serviceType()).isEqualTo("EXPRESS"));
        assertThat(detail.zones()).extracting(z -> z.city()).containsExactly("Casablanca", "Rabat");
        assertThat(detail.reviews()).containsExactly(review);
        // Module fleet absent : la fiche reste disponible, sans capacité.
        assertThat(detail.fleet().operationalVehicles()).isZero();
    }

    @Test
    @DisplayName("Fiche d'un transporteur non publié ou d'une entreprise suspendue : 404")
    void hiddenCarrierIsNotFound() {
        UUID hidden = UUID.randomUUID();
        when(carriers.findListedOnMarketplace(eq(hidden))).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.carrier(hidden)).isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("Aucun transporteur visible : page vide, sans appel inutile aux autres modules")
    void emptyCatalog() {
        when(carriers.listListedOnMarketplace()).thenReturn(List.of());
        when(carriers.publicCoverageZones(anyCollection())).thenReturn(Map.of());
        PageResponse<PublicCarrierCard> page = service.search(null, 0, 20);
        assertThat(page.content()).isEmpty();
        assertThat(page.totalPages()).isZero();
        verify(offers, never()).findAllByStatusAndCarrierIdInOrderByNameAsc(any(), anyCollection());
    }
}
