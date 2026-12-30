package org.saas.logisphere.marketplace.service;

import org.saas.logisphere.carrier.dto.CarrierProfile;
import org.saas.logisphere.carrier.dto.ZoneView;
import org.saas.logisphere.carrier.service.CarrierService;
import org.saas.logisphere.marketplace.dto.OfferRequest;
import org.saas.logisphere.marketplace.dto.OfferTerms;
import org.saas.logisphere.marketplace.dto.OfferView;
import org.saas.logisphere.marketplace.dto.ServiceOfferPublished;
import org.saas.logisphere.marketplace.dto.ServiceOfferSubmitted;
import org.saas.logisphere.marketplace.infrastructure.entity.AcceptanceMode;
import org.saas.logisphere.marketplace.infrastructure.entity.OfferScope;
import org.saas.logisphere.marketplace.infrastructure.entity.OfferStatus;
import org.saas.logisphere.marketplace.infrastructure.entity.ServiceOffer;
import org.saas.logisphere.marketplace.infrastructure.entity.ServiceType;
import org.saas.logisphere.marketplace.infrastructure.repository.ServiceOfferRepository;
import org.saas.logisphere.shared.domain.AuditRecord;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.ForbiddenOperationException;
import org.saas.logisphere.shared.domain.NotFoundException;
import org.saas.logisphere.shared.domain.TransportMode;
import org.saas.logisphere.tenant.dto.EmployeeRole;
import org.saas.logisphere.tenant.dto.TenantMembership;
import org.saas.logisphere.tenant.service.TenantService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Offres de service du transporteur (spec 05 US-COM-02/03, spec 12 US-LFA-05) et accès des modules pricing et
 * booking aux conditions d'une offre.
 * <ul>
 *   <li>Gestion : ADMIN et SALES du tenant ({@code /api/v1/tenants/{tenantId}/offers}) ; offre d'un autre tenant → 404.</li>
 *   <li>Cycle : DRAFT → PENDING_VALIDATION (RG-COM-01 : une grille valide et une zone de couverture) → PUBLISHED
 *   (LogiFlow) ou retour DRAFT avec motif ; PUBLISHED ↔ SUSPENDED.</li>
 *   <li>Concurrence : verrou optimiste, la version lue est comparée avant modification (409 sinon, RG-TR-42).</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class OfferService {

    private static final EmployeeRole[] MANAGERS = {EmployeeRole.ADMIN, EmployeeRole.SALES};

    private final ServiceOfferRepository offers;
    private final TenantService tenants;
    private final CarrierService carriers;
    private final ObjectProvider<OfferPricingCheck> pricingCheck;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    OfferService(ServiceOfferRepository offers, TenantService tenants, CarrierService carriers,
                 ObjectProvider<OfferPricingCheck> pricingCheck, ApplicationEventPublisher events, Clock clock) {
        this.offers = offers;
        this.tenants = tenants;
        this.carriers = carriers;
        this.pricingCheck = pricingCheck;
        this.events = events;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- Écran « Mes offres » (ADMIN, SALES)

    public List<OfferView> list(UUID userId, UUID tenantId) {
        tenants.requireMembership(tenantId, userId, MANAGERS);
        return offers.findAllByTenantIdOrderByCreatedAtDesc(tenantId).stream().map(OfferService::view).toList();
    }

    public OfferView get(UUID userId, UUID tenantId, UUID offerId) {
        tenants.requireMembership(tenantId, userId, MANAGERS);
        return view(requireOffer(tenantId, offerId));
    }

    @Transactional
    public OfferView create(UUID userId, UUID tenantId, OfferRequest request) {
        TenantMembership member = tenants.requireMembership(tenantId, userId, MANAGERS);
        requireActiveTenant(member);
        CarrierProfile carrier = carriers.getProfile(userId, tenantId);
        ServiceOffer offer = ServiceOffer.draft(tenantId, carrier.id(), request.name(),
                enumValue(ServiceType.class, request.serviceType(), "serviceType"),
                enumValue(TransportMode.class, request.transportMode(), "transportMode"),
                enumValue(OfferScope.class, request.scope(), "scope"));
        apply(offer, request);
        offers.save(offer);
        events.publishEvent(new AuditRecord(tenantId, userId, "SERVICE_OFFER_CREATED", "SERVICE_OFFER",
                offer.getId(), Map.of("name", offer.getName())));
        return view(offer);
    }

    /** Modification ; s'applique aux nouveaux devis seulement (US-COM-03 CA2). */
    @Transactional
    public OfferView update(UUID userId, UUID tenantId, UUID offerId, OfferRequest request) {
        tenants.requireMembership(tenantId, userId, MANAGERS);
        ServiceOffer offer = requireOffer(tenantId, offerId);
        requireVersion(offer, request.version());
        if (offer.getStatus() == OfferStatus.PENDING_VALIDATION) {
            throw new ConflictException("OFFER_UNDER_REVIEW", "L'offre est en cours de validation par LogiFlow");
        }
        offer.rename(request.name(), enumValue(ServiceType.class, request.serviceType(), "serviceType"),
                enumValue(TransportMode.class, request.transportMode(), "transportMode"),
                enumValue(OfferScope.class, request.scope(), "scope"));
        apply(offer, request);
        events.publishEvent(new AuditRecord(tenantId, userId, "SERVICE_OFFER_UPDATED", "SERVICE_OFFER",
                offer.getId(), Map.of("status", offer.getStatus().name())));
        return view(offer);
    }

    /**
     * DRAFT → PENDING_VALIDATION. RG-COM-01 : au moins une zone de couverture non exclue et une grille tarifaire
     * valide aujourd'hui ou plus tard (vérifiée par le module pricing via {@link OfferPricingCheck}).
     */
    @Transactional
    public OfferView submit(UUID userId, UUID tenantId, UUID offerId, Long expectedVersion) {


        TenantMembership member = tenants.requireMembership(tenantId, userId, MANAGERS);
        requireActiveTenant(member);
        ServiceOffer offer = requireOffer(tenantId, offerId);
        requireVersion(offer, expectedVersion);
        List<ZoneView> zones = carriers.publicCoverageZones(List.of(tenantId)).getOrDefault(tenantId, List.of());


        if (zones.stream().noneMatch(z -> !z.excluded())) {
            throw new DomainException("COVERAGE_ZONE_REQUIRED",
                    "Définissez au moins une zone de couverture avant de soumettre l'offre");
        }
        OfferPricingCheck check = pricingCheck.getIfAvailable();
        if (check != null && !check.hasCurrentOrFutureRateCard(tenantId, offerId, LocalDate.now(clock))) {
            throw new DomainException("RATE_CARD_REQUIRED",
                    "Ajoutez une grille tarifaire valide avant de soumettre l'offre");
        }
        offer.submitForValidation();
        events.publishEvent(new ServiceOfferSubmitted(offer.getId(), tenantId, offer.getCarrierId(),
                offer.getServiceType().name(), clock.instant()));
        events.publishEvent(AuditRecord.of(tenantId, userId, "SERVICE_OFFER_SUBMITTED", "SERVICE_OFFER", offer.getId()));
        return view(offer);
    }

    /** PUBLISHED → SUSPENDED (US-COM-03 CA1) : retirée de la marketplace, les réservations en cours continuent. */
    @Transactional
    public OfferView suspend(UUID userId, UUID tenantId, UUID offerId, Long expectedVersion) {


        tenants.requireMembership(tenantId, userId, MANAGERS);
        ServiceOffer offer = requireOffer(tenantId, offerId);
        requireVersion(offer, expectedVersion);
        offer.suspend();
        events.publishEvent(AuditRecord.of(tenantId, userId, "SERVICE_OFFER_SUSPENDED", "SERVICE_OFFER", offer.getId()));
        return view(offer);
    }

    /** SUSPENDED → PUBLISHED : l'offre a déjà été validée par LogiFlow, la remise en ligne est immédiate. */
    @Transactional
    public OfferView resume(UUID userId, UUID tenantId, UUID offerId, Long expectedVersion) {
        TenantMembership member = tenants.requireMembership(tenantId, userId, MANAGERS);
        requireActiveTenant(member);
        ServiceOffer offer = requireOffer(tenantId, offerId);
        requireVersion(offer, expectedVersion);
        if (offer.getStatus() != OfferStatus.SUSPENDED) {
            throw new ConflictException("OFFER_NOT_SUSPENDED", "Seule une offre suspendue peut être réactivée");
        }
        offer.publish();
        events.publishEvent(AuditRecord.of(tenantId, userId, "SERVICE_OFFER_RESUMED", "SERVICE_OFFER", offer.getId()));
        return view(offer);
    }

    // ---------------------------------------------------------------- Modération LogiFlow (/internal, US-LFA-05)

    public List<OfferView> listPendingValidation() {
        return offers.findAllByStatusOrderByUpdatedAtAsc(OfferStatus.PENDING_VALIDATION).stream()
                .map(OfferService::view).toList();
    }

    /** Validation : PENDING_VALIDATION → PUBLISHED. Idempotent si l'offre est déjà publiée. */
    @Transactional
    public OfferView publish(UUID offerId) {
        ServiceOffer offer = offers.findById(offerId)
                .orElseThrow(() -> new NotFoundException("Offre introuvable"));
        if (offer.isPublished()) {
            return view(offer);
        }
        if (offer.getStatus() != OfferStatus.PENDING_VALIDATION) {
            throw new ConflictException("OFFER_NOT_PENDING", "L'offre n'est pas en attente de validation");
        }
        offer.publish();
        events.publishEvent(new ServiceOfferPublished(offer.getId(), offer.getTenantId(), offer.getCarrierId(),
                clock.instant()));
        events.publishEvent(AuditRecord.of(offer.getTenantId(), null, "SERVICE_OFFER_PUBLISHED", "SERVICE_OFFER",
                offer.getId()));
        return view(offer);
    }

    /** Refus motivé : retour en DRAFT avec le motif, visible par le commercial. */
    @Transactional
    public OfferView reject(UUID offerId, String reason) {
        ServiceOffer offer = offers.findById(offerId)
                .orElseThrow(() -> new NotFoundException("Offre introuvable"));
        offer.rejectValidation(reason);
        events.publishEvent(new AuditRecord(offer.getTenantId(), null, "SERVICE_OFFER_REJECTED", "SERVICE_OFFER",
                offer.getId(), Map.of("reason", offer.getRejectionReason())));
        return view(offer);
    }

    // ---------------------------------------------------------------- Pour les modules pricing et booking

    /**
     * Conditions d'une offre du tenant, quel que soit son statut (grilles et simulateur du commercial).
     * L'appelant a vérifié l'appartenance de l'utilisateur au tenant ; offre d'un autre tenant → 404.
     */
    public OfferTerms requireTenantOffer(UUID tenantId, UUID offerId) {
        ServiceOffer offer = requireOffer(tenantId, offerId);
        return terms(offer, null);
    }

    /**
     * Comme {@link #requireTenantOffer(UUID, UUID)}, en verrouillant la ligne de l'offre jusqu'à la fin de la
     * transaction de l'appelant (obligatoire) : sérialise les écritures de grilles d'une même offre.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public OfferTerms lockTenantOffer(UUID tenantId, UUID offerId) {
        return offers.lockByTenantIdAndId(tenantId, offerId).map(o -> terms(o, null))
                .orElseThrow(() -> new NotFoundException("Offre introuvable"));
    }

    /**
     * Offre réservable : PUBLISHED et transporteur visible sur la marketplace (profil publié, tenant actif,
     * RG-VIS-01 / RG-TR-51). Vide sinon : l'appelant répond 404 ou 422 sans distinguer les cas.
     */
    public Optional<OfferTerms> findBookableOffer(UUID offerId) {
        return offers.findByIdAndStatus(offerId, OfferStatus.PUBLISHED)
                .flatMap(o -> carriers.findListedOnMarketplace(o.getCarrierId())
                        .map(c -> terms(o, c.displayName())));
    }

    /**
     * Toutes les offres réservables, pour comparer les transporteurs (US-B2B-04 CA3 « le moins cher compatible »).
     * Deux requêtes au total, quel que soit le nombre de transporteurs : transporteurs visibles (avec statut des
     * tenants en lot), puis offres publiées {@code carrier_id IN (...)}.
     *
     * @param carrierTenantId si non nul, seulement les offres de ce transporteur (stratégie « transporteur imposé »)
     */
    public List<OfferTerms> listBookableOffers(UUID carrierTenantId) {
        Map<UUID, CarrierProfile> listed = carriers.listListedOnMarketplace().stream()
                .filter(c -> carrierTenantId == null || carrierTenantId.equals(c.tenantId()))
                .collect(Collectors.toMap(CarrierProfile::id, Function.identity()));
        if (listed.isEmpty()) {
            return List.of();
        }
        return offers.findAllByStatusAndCarrierIdInOrderByNameAsc(OfferStatus.PUBLISHED, listed.keySet()).stream()
                .map(o -> terms(o, listed.get(o.getCarrierId()).displayName()))
                .toList();
    }

    /** Offres réservables d'un transporteur de la marketplace (estimation publique sur sa fiche). */
    public List<OfferTerms> listBookableOffersOfCarrier(UUID carrierId) {
        return carriers.findListedOnMarketplace(carrierId)
                .map(c -> offers.findAllByStatusAndCarrierIdInOrderByNameAsc(OfferStatus.PUBLISHED, List.of(c.id()))
                        .stream().map(o -> terms(o, c.displayName())).toList())
                .orElse(List.of());
    }

    // ---------------------------------------------------------------- Interne

    private ServiceOffer requireOffer(UUID tenantId, UUID offerId) {
        return offers.findByTenantIdAndId(tenantId, offerId)
                .orElseThrow(() -> new NotFoundException("Offre introuvable"));
    }

    private static void apply(ServiceOffer offer, OfferRequest r) {
        offer.defineLimits(r.maxWeightKg(), r.maxLengthCm());
        offer.defineOptions(r.homePickup(), r.relayDropoff(), r.codAllowed());
        offer.defineCashOnDelivery(r.codAllowed() ? r.codMaxAmount() : null, r.currency());
        offer.defineTransitTime(r.estimatedDaysMin(), r.estimatedDaysMax());
        offer.defineDeliveryAttemptLimit(r.maxDeliveryAttempts());
        offer.defineAcceptance(r.acceptanceMode() == null || r.acceptanceMode().isBlank() ? AcceptanceMode.MANUAL
                : enumValue(AcceptanceMode.class, r.acceptanceMode(), "acceptanceMode"), r.responseSlaHours());
    }

    private static void requireVersion(ServiceOffer offer, Long expectedVersion) {
        if (expectedVersion == null) {
            throw new DomainException("VERSION_REQUIRED", "Version de l'offre obligatoire (rechargez la page)");
        }
        if (!expectedVersion.equals(offer.getVersion())) {
            throw new ConflictException("STALE_VERSION", "L'offre a été modifiée entre-temps ; rechargez");
        }
    }

    /** RG-TR-51 : un tenant suspendu ne crée ni ne publie d'offre. */
    private static void requireActiveTenant(TenantMembership member) {
        if (!"ACTIVE".equals(member.tenantStatus())) {
            throw new ForbiddenOperationException("TENANT_NOT_ACTIVE", "Votre espace n'est pas actif");
        }
    }

    static <E extends Enum<E>> E enumValue(Class<E> type, String value, String field) {
        try {
            return Enum.valueOf(type, value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new DomainException("INVALID_" + field.toUpperCase(Locale.ROOT), "Valeur invalide pour " + field);
        }
    }

    static OfferView view(ServiceOffer o) {
        return new OfferView(o.getId(), o.getCarrierId(), o.getName(), o.getServiceType().name(),
                o.getTransportMode().name(), o.getScope().name(), o.getMaxWeightKg(), o.getMaxLengthCm(),
                o.isHomePickup(), o.isRelayDropoff(), o.isCodAllowed(), o.getCodMaxAmount(), o.getCurrency(),
                o.getEstimatedDaysMin(), o.getEstimatedDaysMax(), o.getAcceptanceMode().name(),
                o.getResponseSlaHours(), o.getStatus().name(), o.getRejectionReason(), o.getUpdatedAt(),
                o.getVersion(), o.getMaxDeliveryAttempts());
    }

    static OfferTerms terms(ServiceOffer o, String carrierName) {
        return new OfferTerms(o.getId(), o.getTenantId(), o.getCarrierId(), carrierName, o.getName(),
                o.getServiceType().name(), o.getTransportMode().name(), o.getScope().name(), o.getMaxWeightKg(),
                o.getMaxLengthCm(), o.isHomePickup(), o.isRelayDropoff(), o.isCodAllowed(), o.getCodMaxAmount(),
                o.getCurrency(), o.getEstimatedDaysMin(), o.getEstimatedDaysMax(),
                o.getAcceptanceMode() == AcceptanceMode.AUTO, o.getResponseSlaHours(), o.isPublished(), o.getMaxDeliveryAttempts());
    }
}
