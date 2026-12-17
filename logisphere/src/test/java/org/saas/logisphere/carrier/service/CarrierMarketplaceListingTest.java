package org.saas.logisphere.carrier.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.carrier.dto.CarrierProfile;
import org.saas.logisphere.carrier.infrastructure.entity.Carrier;
import org.saas.logisphere.carrier.infrastructure.entity.MarketplaceStatus;
import org.saas.logisphere.carrier.infrastructure.repository.AgencyRepository;
import org.saas.logisphere.carrier.infrastructure.repository.CarrierRepository;
import org.saas.logisphere.carrier.infrastructure.repository.CoverageZoneRepository;
import org.saas.logisphere.carrier.infrastructure.repository.HubRepository;
import org.saas.logisphere.identity.service.IdentityService;
import org.saas.logisphere.tenant.service.TenantService;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** RG-VIS-01 : seuls les transporteurs PUBLISHED d'une entreprise active apparaissent sur la marketplace. */
class CarrierMarketplaceListingTest {

    private final CarrierRepository carriers = mock(CarrierRepository.class);
    private final TenantService tenants = mock(TenantService.class);
    private final CarrierService service = new CarrierService(carriers, mock(AgencyRepository.class),
            mock(HubRepository.class), mock(CoverageZoneRepository.class), mock(IdentityService.class), tenants,
            mock(ApplicationEventPublisher.class), Clock.systemUTC());

    private static Carrier published(String name) {
        Carrier c = Carrier.create(UUID.randomUUID(), name + " SARL", name);
        c.submitForValidation();
        c.publish();
        return c;
    }

    @Test
    @DisplayName("Un profil resté PUBLISHED d'une entreprise suspendue n'est ni listé ni consultable")
    void suspendedTenantIsNeverListed() {
        Carrier active = published("Atlas");
        Carrier suspended = published("Sahara");
        when(carriers.findAllByMarketplaceStatus(MarketplaceStatus.PUBLISHED)).thenReturn(List.of(active, suspended));
        when(tenants.isActive(active.getTenantId())).thenReturn(true);
        when(tenants.isActive(suspended.getTenantId())).thenReturn(false);
        // Liste : statut des tenants lu en une seule requête (pas de N+1).
        when(tenants.activeTenantIds(any())).thenReturn(Set.of(active.getTenantId()));
        when(carriers.findById(suspended.getId())).thenReturn(Optional.of(suspended));
        when(carriers.findById(active.getId())).thenReturn(Optional.of(active));

        assertThat(service.listListedOnMarketplace()).extracting(CarrierProfile::displayName).containsExactly("Atlas");
        assertThat(service.listPublished()).extracting(CarrierProfile::displayName).containsExactly("Atlas");
        assertThat(service.findListedOnMarketplace(suspended.getId())).isEmpty();
        assertThat(service.findListedOnMarketplace(active.getId())).isPresent();
    }

    @Test
    @DisplayName("Un profil non publié (HIDDEN, PENDING_VALIDATION) n'est pas consultable, même tenant actif")
    void unpublishedProfileIsNotFound() {
        Carrier hidden = Carrier.create(UUID.randomUUID(), "Caché SARL", "Caché");
        when(carriers.findById(hidden.getId())).thenReturn(Optional.of(hidden));
        when(tenants.isActive(hidden.getTenantId())).thenReturn(true);
        assertThat(service.findListedOnMarketplace(hidden.getId())).isEmpty();
    }
}
