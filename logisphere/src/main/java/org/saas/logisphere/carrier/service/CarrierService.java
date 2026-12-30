package org.saas.logisphere.carrier.service;

import org.saas.logisphere.shared.domain.NotFoundException;

import org.saas.logisphere.carrier.dto.Address;
import org.saas.logisphere.carrier.dto.CarrierProfile;
import org.saas.logisphere.carrier.dto.CarrierRegistration;
import org.saas.logisphere.carrier.dto.NewAgency;
import org.saas.logisphere.carrier.dto.NewCoverageZone;
import org.saas.logisphere.carrier.dto.NewHub;
import org.saas.logisphere.carrier.dto.RegisterCarrier;
import org.saas.logisphere.carrier.dto.SiteView;
import org.saas.logisphere.carrier.dto.UpdateProfile;
import org.saas.logisphere.carrier.dto.ZoneView;

import org.saas.logisphere.carrier.dto.CarrierPublished;
import org.saas.logisphere.carrier.infrastructure.entity.Agency;
import org.saas.logisphere.carrier.infrastructure.entity.Carrier;
import org.saas.logisphere.carrier.infrastructure.entity.CoverageZone;
import org.saas.logisphere.carrier.infrastructure.entity.Hub;
import org.saas.logisphere.carrier.infrastructure.entity.MarketplaceStatus;
import org.saas.logisphere.carrier.infrastructure.entity.PostalAddress;
import org.saas.logisphere.carrier.infrastructure.repository.AgencyRepository;
import org.saas.logisphere.carrier.infrastructure.repository.CarrierRepository;
import org.saas.logisphere.carrier.infrastructure.repository.CoverageZoneRepository;
import org.saas.logisphere.carrier.infrastructure.repository.HubRepository;
import org.saas.logisphere.identity.service.IdentityService;
import org.saas.logisphere.identity.dto.NewUser;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.tenant.dto.EmployeeRole;
import org.saas.logisphere.tenant.service.TenantService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Inscription et configuration des entreprises de transport. Chaque méthode appelée depuis l'application
 * Business commence par {@code tenants.requireMembership(...)} : le tenantId du chemin n'est jamais cru tel quel.
 */
@Service
@Transactional
public class CarrierService {

    private final CarrierRepository carriers;
    private final AgencyRepository agencies;
    private final HubRepository hubs;
    private final CoverageZoneRepository zones;
    private final IdentityService identity;
    private final TenantService tenants;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final CarrierValidator domain = new CarrierValidator();

    CarrierService(CarrierRepository carriers, AgencyRepository agencies, HubRepository hubs,
                              CoverageZoneRepository zones, IdentityService identity, TenantService tenants,
                              ApplicationEventPublisher events, Clock clock) {
        this.carriers = carriers;
        this.agencies = agencies;
        this.hubs = hubs;
        this.zones = zones;
        this.identity = identity;
        this.tenants = tenants;
        this.events = events;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- Inscription
    public CarrierRegistration register(RegisterCarrier command) {
        String legalName = requireText(command.legalName(), "Raison sociale", 200);
        String displayName = command.displayName() == null || command.displayName().isBlank()
                ? legalName : requireText(command.displayName(), "Nom commercial", 200);
        UUID userId = identity.registerUser(new NewUser(command.email(), command.password(), command.firstName(),
                command.lastName(), command.phone(), command.locale() == null ? "fr" : command.locale()));
        UUID tenantId = tenants.registerPendingTenant(legalName, userId);
        Carrier carrier = carriers.save(Carrier.create(tenantId, legalName, displayName));
        return new CarrierRegistration(userId, tenantId, carrier.getId(), "UNDER_REVIEW");
    }

    // ---------------------------------------------------------------- Profil

    @Transactional(readOnly = true)
    public CarrierProfile getProfile(UUID userId, UUID tenantId) {
        tenants.requireMembership(tenantId, userId);
        return profile(requireCarrier(tenantId));
    }
    public CarrierProfile updateProfile(UUID userId, UUID tenantId, UpdateProfile command) {
        tenants.requireMembership(tenantId, userId, EmployeeRole.SALES);
        Carrier carrier = requireCarrier(tenantId);
        carrier.updateProfile(requireText(command.displayName(), "Nom commercial", 200), command.description(),
                command.logoUrl(), command.publicEmail(), command.publicPhone(),
                CarrierJson.openingHours(command.openingHours()), command.terms());
        return profile(carrier);
    }
    public CarrierProfile submitForValidation(UUID userId, UUID tenantId) {
        tenants.requireMembership(tenantId, userId, EmployeeRole.ADMIN);
        if (!tenants.isActive(tenantId)) {
            throw new ConflictException("L'entreprise doit d'abord être validée par Logisphere");
        }
        Carrier carrier = requireCarrier(tenantId);
        long activeSites = agencies.findAllByTenantIdOrderByNameAsc(tenantId).stream().filter(Agency::isActive).count()
                + hubs.findAllByTenantIdOrderByNameAsc(tenantId).stream().filter(Hub::isActive).count();
        List<String> missing = domain.missingForPublication(carrier,
                zones.countByTenantIdAndExcludedFalse(tenantId), activeSites);
        if (!missing.isEmpty()) {
            throw new DomainException("Profil incomplet : " + String.join(", ", missing));
        }
        carrier.submitForValidation();
        return profile(carrier);
    }
    public CarrierProfile hide(UUID userId, UUID tenantId) {
        tenants.requireMembership(tenantId, userId, EmployeeRole.ADMIN);
        Carrier carrier = requireCarrier(tenantId);
        carrier.hide();
        return profile(carrier);
    }

    // ---------------------------------------------------------------- Agences et hubs
    public SiteView openAgency(UUID userId, UUID tenantId, NewAgency command) {
        tenants.requireMembership(tenantId, userId, EmployeeRole.ADMIN);
        String code = domain.normalizeSiteCode(command.code());
        if (agencies.existsByTenantIdAndCode(tenantId, code)) {
            throw new ConflictException("Code d'agence déjà utilisé : " + code);
        }
        Agency agency = agencies.save(Agency.open(tenantId, requireText(command.name(), "Nom", 200), code,
                postal(command.address()), command.relayPoint()));
        return view(agency);
    }

    @Transactional(readOnly = true)
    public List<SiteView> listAgencies(UUID userId, UUID tenantId) {
        tenants.requireMembership(tenantId, userId);
        return agencies.findAllByTenantIdOrderByNameAsc(tenantId).stream().map(CarrierService::view).toList();
    }

    /**
     * Pour les autres modules (fleet, dispatch) : vrai si l'agence existe, est ouverte et appartient au tenant.
     * L'appelant doit avoir vérifié l'appartenance de l'utilisateur au tenant.
     */
    @Transactional(readOnly = true)
    public boolean isActiveAgency(UUID tenantId, UUID agencyId) {
        return agencies.findByIdAndTenantId(agencyId, tenantId).map(Agency::isActive).orElse(false);
    }

    /** Appartenance d'une agence, même fermée, pour les filtres historiques. Appelant autorisé au préalable. */
    @Transactional(readOnly = true)
    public boolean ownsAgency(UUID tenantId, UUID agencyId) {
        return agencies.findByIdAndTenantId(agencyId, tenantId).isPresent();
    }

    /** Vérifie l'agence dans la transaction de rattachement ; une fermeture concurrente attend le commit. */
    public boolean lockActiveAgency(UUID tenantId, UUID agencyId) {
        return agencies.lockByTenantIdAndId(tenantId, agencyId).map(Agency::isActive).orElse(false);
    }

    public SiteView closeAgency(UUID userId, UUID tenantId, UUID agencyId) {
        tenants.requireMembership(tenantId, userId, EmployeeRole.ADMIN);
        Agency agency = agencies.findByIdAndTenantId(agencyId, tenantId)
                .orElseThrow(() -> new NotFoundException("Introuvable : " + agencyId));
        agency.close();
        return view(agency);
    }
    public SiteView openHub(UUID userId, UUID tenantId, NewHub command) {
        tenants.requireMembership(tenantId, userId, EmployeeRole.ADMIN);
        String code = domain.normalizeSiteCode(command.code());
        if (hubs.existsByTenantIdAndCode(tenantId, code)) {
            throw new ConflictException("Code de hub déjà utilisé : " + code);
        }
        if (command.capacityM3() != null && command.capacityM3().signum() <= 0) {
            throw new DomainException("La capacité doit être positive");
        }
        Hub hub = hubs.save(Hub.open(tenantId, requireText(command.name(), "Nom", 200), code,
                postal(command.address()), command.capacityM3()));
        return view(hub);
    }

    @Transactional(readOnly = true)
    public List<SiteView> listHubs(UUID userId, UUID tenantId) {
        tenants.requireMembership(tenantId, userId);
        return hubs.findAllByTenantIdOrderByNameAsc(tenantId).stream().map(CarrierService::view).toList();
    }
    public SiteView closeHub(UUID userId, UUID tenantId, UUID hubId) {
        tenants.requireMembership(tenantId, userId, EmployeeRole.ADMIN);
        Hub hub = hubs.findByIdAndTenantId(hubId, tenantId).orElseThrow(() -> new NotFoundException("Introuvable : " + hubId));
        hub.close();
        return view(hub);
    }

    // ---------------------------------------------------------------- Zones de couverture
    public ZoneView defineCoverageZone(UUID userId, UUID tenantId, NewCoverageZone command) {
        tenants.requireMembership(tenantId, userId, EmployeeRole.ADMIN);
        List<String> postalCodes = domain.normalizePostalCodes(command.postalCodes());
        domain.requireZoneTarget(command.region(), command.city(), postalCodes);
        CoverageZone zone = zones.save(CoverageZone.define(tenantId, requireText(command.name(), "Nom", 100),
                command.countryCode(), command.region(), command.city(), CarrierJson.postalCodes(postalCodes),
                command.excluded()));
        return view(zone);
    }

    @Transactional(readOnly = true)
    public List<ZoneView> listCoverageZones(UUID userId, UUID tenantId) {
        tenants.requireMembership(tenantId, userId);
        return zones.findAllByTenantIdOrderByNameAsc(tenantId).stream().map(CarrierService::view).toList();
    }
    public void deleteCoverageZone(UUID userId, UUID tenantId, UUID zoneId) {
        tenants.requireMembership(tenantId, userId, EmployeeRole.ADMIN);
        CoverageZone zone = zones.findByIdAndTenantId(zoneId, tenantId)
                .orElseThrow(() -> new NotFoundException("Introuvable : " + zoneId));
        zones.delete(zone);
    }

    // ---------------------------------------------------------------- Événements tenant
    public void ensureProfile(UUID tenantId, String companyName) {
        if (carriers.findByTenantId(tenantId).isEmpty()) {
            carriers.save(Carrier.create(tenantId, companyName, companyName));
        }
    }
    public void hideBecauseTenantInactive(UUID tenantId) {
        carriers.findByTenantId(tenantId)
                .filter(c -> c.getMarketplaceStatus() == MarketplaceStatus.PUBLISHED
                        || c.getMarketplaceStatus() == MarketplaceStatus.PENDING_VALIDATION)
                .ifPresent(Carrier::hide);
    }

    // ---------------------------------------------------------------- Modération (Odoo)

    /**
     * Transporteurs publiés sur la marketplace (données publiques uniquement, RG-TR-11), par exemple pour qu'un
     * client professionnel choisisse le transporteur d'un lot d'import (US-B2B-04 CA3).
     */
    @Transactional(readOnly = true)
    public List<CarrierProfile> listPublished() {
        return listListedOnMarketplace();
    }

    // ---------------------------------------------------------------- Marketplace publique (module marketplace)

    /**
     * Transporteurs visibles sur la marketplace publique. RG-VIS-01 : le profil doit être {@code PUBLISHED}
     * <b>et</b> le tenant actif ; un tenant SUSPENDED ou CLOSED n'apparaît jamais, même si son profil est
     * resté PUBLISHED (double contrôle, en plus du masquage automatique à la suspension).
     */
    @Transactional(readOnly = true)
    public List<CarrierProfile> listListedOnMarketplace() {
        List<Carrier> published = carriers.findAllByMarketplaceStatus(MarketplaceStatus.PUBLISHED);
        // Une seule requête pour le statut des tenants (pas d'appel par transporteur : N+1).
        java.util.Set<UUID> active = tenants.activeTenantIds(published.stream().map(Carrier::getTenantId).toList());
        return published.stream()
                .filter(c -> active.contains(c.getTenantId()))
                .map(CarrierService::profile).toList();
    }

    /**
     * Fiche d'un transporteur visible sur la marketplace (mêmes conditions que {@link #listListedOnMarketplace()}).
     * Vide si le transporteur n'existe pas, n'est pas publié ou si son tenant n'est pas actif : l'appelant
     * répond alors 404, sans distinguer les cas (pas de fuite d'information).
     */
    @Transactional(readOnly = true)
    public Optional<CarrierProfile> findListedOnMarketplace(UUID carrierId) {
        return carriers.findById(carrierId)
                .filter(Carrier::isPublished)
                .filter(c -> tenants.isActive(c.getTenantId()))
                .map(CarrierService::profile);
    }

    /**
     * Zones de couverture (incluses et exclues) de plusieurs transporteurs, indexées par tenant.
     * Réservé à la marketplace publique : l'appelant ne passe que des tenants issus de
     * {@link #listListedOnMarketplace()} ou {@link #findListedOnMarketplace(UUID)}.
     */
    @Transactional(readOnly = true)
    public Map<UUID, List<ZoneView>> publicCoverageZones(Collection<UUID> tenantIds) {
        if (tenantIds == null || tenantIds.isEmpty()) {
            return Map.of();
        }
        return zones.findAllByTenantIdInOrderByNameAsc(tenantIds).stream()
                .collect(Collectors.groupingBy(CoverageZone::getTenantId,
                        Collectors.mapping(CarrierService::view, Collectors.toList())));
    }

    /** Vrai si le tenant a un profil transporteur publié (réservable par les clients). */
    @Transactional(readOnly = true)
    public boolean isPublishedCarrier(UUID tenantId) {
        return tenantId != null && carriers.findByTenantId(tenantId).map(Carrier::isPublished).orElse(false);
    }

    @Transactional(readOnly = true)
    public List<CarrierProfile> listPendingValidation() {
        return carriers.findAllByMarketplaceStatus(MarketplaceStatus.PENDING_VALIDATION).stream()
                .map(CarrierService::profile).toList();
    }
    public CarrierProfile publish(UUID tenantId) {
        Carrier carrier = requireCarrier(tenantId);
        if (carrier.isPublished()) {
            return profile(carrier);
        }
        if (!tenants.isActive(tenantId)) {
            throw new ConflictException("Le tenant n'est pas actif");
        }
        carrier.publish();
        events.publishEvent(new CarrierPublished(carrier.getId(), tenantId, clock.instant()));
        return profile(carrier);
    }
    public CarrierProfile rejectPublication(UUID tenantId) {
        Carrier carrier = requireCarrier(tenantId);
        carrier.hide();
        return profile(carrier);
    }
    public CarrierProfile block(UUID tenantId) {
        Carrier carrier = requireCarrier(tenantId);
        carrier.block();
        return profile(carrier);
    }

    // ---------------------------------------------------------------- Interne

    private Carrier requireCarrier(UUID tenantId) {
        return carriers.findByTenantId(tenantId).orElseThrow(() -> new NotFoundException("Introuvable : " + tenantId));
    }

    private static String requireText(String value, String label, int max) {
        if (value == null || value.isBlank() || value.strip().length() > max) {
            throw new DomainException(label + " invalide");
        }
        return value.strip();
    }

    private static PostalAddress postal(Address a) {
        Objects.requireNonNull(a, "address");
        return new PostalAddress(a.line1(), a.line2(), a.city(), a.region(), a.postalCode(), a.countryCode(),
                a.latitude(), a.longitude());
    }

    private static Address address(PostalAddress p) {
        return new Address(p.line1(), p.line2(), p.city(), p.region(), p.postalCode(), p.countryCode(),
                p.latitude(), p.longitude());
    }

    private static CarrierProfile profile(Carrier c) {
        return new CarrierProfile(c.getId(), c.getTenantId(), c.getLegalName(), c.getDisplayName(), c.getDescription(),
                c.getLogoUrl(), c.getPublicEmail(), c.getPublicPhone(), CarrierJson.openingHours(c.getOpeningHours()),
                c.getTerms(), c.getRatingAvg(), c.getRatingCount(), c.getMarketplaceStatus().name());
    }

    private static SiteView view(Agency a) {
        return new SiteView(a.getId(), "AGENCY", a.getName(), a.getCode(), address(a.getAddress()), a.isRelayPoint(),
                null, a.getStatus().name());
    }

    private static SiteView view(Hub h) {
        return new SiteView(h.getId(), "HUB", h.getName(), h.getCode(), address(h.getAddress()), false,
                h.getCapacityM3(), h.getStatus().name());
    }

    private static ZoneView view(CoverageZone z) {
        return new ZoneView(z.getId(), z.getName(), z.getCountryCode(), z.getRegion(), z.getCity(),
                CarrierJson.postalCodes(z.getPostalCodes()), z.isExcluded());
    }
}
