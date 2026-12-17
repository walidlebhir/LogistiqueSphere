package org.saas.logisphere.pricing.service;

import org.saas.logisphere.carrier.dto.ZoneView;
import org.saas.logisphere.carrier.service.CarrierService;
import org.saas.logisphere.marketplace.dto.OfferTerms;
import org.saas.logisphere.marketplace.service.OfferService;
import org.saas.logisphere.pricing.dto.QuoteBreakdown;
import org.saas.logisphere.pricing.dto.QuotePlan;
import org.saas.logisphere.pricing.dto.RateCardPublished;
import org.saas.logisphere.pricing.dto.RateCardRequest;
import org.saas.logisphere.pricing.dto.RateCardView;
import org.saas.logisphere.pricing.dto.SimulationRequest;
import org.saas.logisphere.pricing.infrastructure.entity.RateCard;
import org.saas.logisphere.pricing.infrastructure.repository.RateCardRepository;
import org.saas.logisphere.shared.domain.AuditRecord;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Money;
import org.saas.logisphere.shared.domain.NotFoundException;
import org.saas.logisphere.tenant.dto.EmployeeRole;
import org.saas.logisphere.tenant.service.TenantService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Grilles tarifaires d'une offre (spec 05 US-COM-04/06) et simulateur (US-COM-04 CA4). Rôles : ADMIN, SALES.
 * <ul>
 *   <li>Une ligne de grille n'est jamais modifiée : un changement de tarif crée une nouvelle ligne datée, les devis
 *   émis gardent leur prix (RG-TR-33, US-COM-06 CA2).</li>
 *   <li>US-COM-04 CA2 : les tranches de poids d'une même (offre, origine, destination, période) ne se chevauchent
 *   pas. Exception US-COM-06 CA1 : une nouvelle grille de <b>même tranche</b> qui commence plus tard termine
 *   automatiquement l'ancienne la veille.</li>
 *   <li>Concurrence : la ligne de l'offre est verrouillée ({@code FOR UPDATE}) pendant le contrôle de chevauchement,
 *   sinon deux créations simultanées pourraient toutes deux passer le contrôle. Un seul verrou par transaction,
 *   transaction courte, aucun appel externe : pas d'interblocage.</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class RateCardService {

    private static final EmployeeRole[] MANAGERS = {EmployeeRole.ADMIN, EmployeeRole.SALES};

    private final RateCardRepository cards;
    private final OfferService offers;
    private final CarrierService carriers;
    private final TenantService tenants;
    private final PricingService pricing;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    RateCardService(RateCardRepository cards, OfferService offers, CarrierService carriers, TenantService tenants,
                    PricingService pricing, ApplicationEventPublisher events, Clock clock) {
        this.cards = cards;
        this.offers = offers;
        this.carriers = carriers;
        this.tenants = tenants;
        this.pricing = pricing;
        this.events = events;
        this.clock = clock;
    }

    public List<RateCardView> list(UUID userId, UUID tenantId, UUID offerId) {
        tenants.requireMembership(tenantId, userId, MANAGERS);
        offers.requireTenantOffer(tenantId, offerId);
        LocalDate today = LocalDate.now(clock);
        return cards.findAllByTenantIdAndServiceOfferIdOrderByWeightFromKgAscValidFromAsc(tenantId, offerId).stream()
                .map(c -> view(c, today)).toList();
    }

    @Transactional
    public RateCardView create(UUID userId, UUID tenantId, UUID offerId, RateCardRequest r) {
        tenants.requireMembership(tenantId, userId, MANAGERS);
        OfferTerms offer = offers.lockTenantOffer(tenantId, offerId);
        LocalDate today = LocalDate.now(clock);
        if (r.validFrom().isBefore(today)) {
            throw new DomainException("RATE_CARD_IN_PAST", "La date d'effet ne peut pas être passée");
        }
        String currency = r.currency() == null ? offer.currency() : r.currency();
        // RG-COM-03 : la grille est dans la devise de l'offre (MAD pour le national Maroc).
        if (!currency.equals(offer.currency())) {
            throw new DomainException("RATE_CARD_CURRENCY", "La grille doit être en " + offer.currency()
                    + ", la devise de l'offre");
        }
        requireOwnZones(tenantId, r.originZoneId(), r.destinationZoneId());
        BigDecimal from = r.weightFromKg().setScale(3, RoundingMode.HALF_EVEN);
        BigDecimal to = r.weightToKg() == null ? null : r.weightToKg().setScale(3, RoundingMode.HALF_EVEN);
        checkPrices(r, currency, to);

        List<RateCard> sameRoute = cards.findAllByTenantIdAndServiceOfferIdOrderByWeightFromKgAscValidFromAsc(
                        tenantId, offerId).stream()
                .filter(c -> c.sameRoute(r.originZoneId(), r.destinationZoneId()))
                .filter(c -> c.overlapsWeight(from, to) && c.overlapsPeriod(r.validFrom(), r.validTo()))
                .toList();
        for (RateCard existing : sameRoute) {
            boolean plannedReplacement = existing.sameWeightBand(from, to)
                    && existing.getValidFrom().isBefore(r.validFrom());
            if (!plannedReplacement) {
                throw new DomainException("RATE_CARD_OVERLAP", "Cette tranche chevauche une grille existante ("
                        + existing.getWeightFromKg().stripTrailingZeros().toPlainString() + " kg, à partir du "
                        + existing.getValidFrom() + ")");
            }
        }
        // US-COM-06 CA1 : l'ancienne grille de même tranche se termine la veille de la nouvelle.
        for (RateCard existing : sameRoute) {
            existing.expireAfter(r.validFrom().minusDays(1));
        }
        RateCard card = cards.save(RateCard.define(tenantId, offerId, r.originZoneId(), r.destinationZoneId(), from,
                to, new Money(scale(r.basePrice()), currency), new Money(scale(r.pricePerKg()), currency),
                r.minimumPrice() == null ? null : new Money(scale(r.minimumPrice()), currency),
                r.volumetricDivisor(), PricingJson.write(r.surcharges()), r.validFrom(), r.validTo()));
        events.publishEvent(new RateCardPublished(card.getId(), tenantId, offerId, card.getValidFrom(),
                clock.instant()));
        // RG-TR-60 : modification de tarif journalisée.
        events.publishEvent(new AuditRecord(tenantId, userId, "RATE_CARD_CREATED", "RATE_CARD", card.getId(),
                Map.of("serviceOfferId", offerId, "validFrom", card.getValidFrom().toString(),
                        "replaced", sameRoute.size())));
        return view(card, today);
    }

    /** Termine une grille après {@code lastDay} (aujourd'hui par défaut) ; elle reste consultable. */
    @Transactional
    public RateCardView close(UUID userId, UUID tenantId, UUID cardId, LocalDate lastDay) {
        tenants.requireMembership(tenantId, userId, MANAGERS);
        RateCard card = requireCard(tenantId, cardId);
        offers.lockTenantOffer(tenantId, card.getServiceOfferId());
        LocalDate today = LocalDate.now(clock);
        LocalDate last = lastDay == null ? today : lastDay;
        if (last.isBefore(today.minusDays(1))) {
            throw new DomainException("RATE_CARD_IN_PAST", "La date de fin ne peut pas être passée");
        }
        if (card.isExpiredOn(today)) {
            throw new ConflictException("RATE_CARD_EXPIRED", "Cette grille est déjà terminée");
        }
        card.expireAfter(last);
        events.publishEvent(new AuditRecord(tenantId, userId, "RATE_CARD_CLOSED", "RATE_CARD", card.getId(),
                Map.of("validTo", last.toString())));
        return view(card, today);
    }

    /**
     * Supprime une grille <b>pas encore en vigueur</b> (erreur de saisie). Une grille déjà applicable a pu servir à
     * des devis : on la termine avec {@link #close}, on ne la supprime pas (409).
     */
    @Transactional
    public void delete(UUID userId, UUID tenantId, UUID cardId) {
        tenants.requireMembership(tenantId, userId, MANAGERS);
        RateCard card = requireCard(tenantId, cardId);
        offers.lockTenantOffer(tenantId, card.getServiceOfferId());
        if (!card.getValidFrom().isAfter(LocalDate.now(clock))) {
            throw new ConflictException("RATE_CARD_IN_USE", "Grille déjà en vigueur : terminez-la au lieu de la supprimer");
        }
        cards.delete(card);
        events.publishEvent(AuditRecord.of(tenantId, userId, "RATE_CARD_DELETED", "RATE_CARD", card.getId()));
    }

    /** US-COM-04 CA4 : devis exact qu'obtiendrait un client, quel que soit le statut de l'offre ; rien n'est enregistré. */
    public QuoteBreakdown simulate(UUID userId, UUID tenantId, UUID offerId, SimulationRequest request) {
        tenants.requireMembership(tenantId, userId, MANAGERS);
        OfferTerms offer = offers.requireTenantOffer(tenantId, offerId);
        LocalDate day = request.pickupDate() != null && request.pickupDate().isAfter(LocalDate.now(clock))
                ? request.pickupDate() : LocalDate.now(clock);
        QuotePlan plan = pricing.plan(List.of(offer), day);
        QuoteCalculator.Result result = pricing.price(plan, offer, request.origin(), request.destination(),
                request.parcel());
        if (!result.priced()) {
            throw new DomainException(result.unavailableReason(), switch (result.unavailableReason()) {
                case QuoteCalculator.OUT_OF_ZONE -> "Trajet hors de vos zones de couverture";
                case QuoteCalculator.LIMITS_EXCEEDED -> "Colis hors des limites de l'offre (poids ou longueur)";
                case QuoteCalculator.INTERNATIONAL_NOT_OFFERED -> "Offre nationale : trajet international impossible";
                default -> "Aucune grille ne couvre ce trajet et ce poids à cette date";
            });
        }
        return result.breakdown();
    }

    // ---------------------------------------------------------------- Interne

    private RateCard requireCard(UUID tenantId, UUID cardId) {
        return cards.findByTenantIdAndId(tenantId, cardId)
                .orElseThrow(() -> new NotFoundException("Grille tarifaire introuvable"));
    }

    /** Les zones d'une grille appartiennent au transporteur et ne sont pas des zones exclues (sinon 404 / 422). */
    private void requireOwnZones(UUID tenantId, UUID origin, UUID destination) {
        if (origin == null && destination == null) {
            return;
        }
        Map<UUID, ZoneView> zones = carriers.publicCoverageZones(List.of(tenantId)).getOrDefault(tenantId, List.of())
                .stream().collect(Collectors.toMap(ZoneView::id, z -> z));
        for (UUID id : new UUID[]{origin, destination}) {
            if (id == null) {
                continue;
            }
            ZoneView zone = zones.get(id);
            if (zone == null) {
                throw new NotFoundException("Zone de couverture introuvable");
            }
            if (zone.excluded()) {
                throw new DomainException("EXCLUDED_ZONE", "Une zone exclue ne peut pas porter de tarif");
            }
        }
    }

    /** RG-COM-02 : prix strictement positif ; minimum ≤ prix de la tranche au poids maximal. */
    private static void checkPrices(RateCardRequest r, String currency, BigDecimal weightTo) {
        if (r.basePrice().signum() == 0 && r.pricePerKg().signum() == 0) {
            throw new DomainException("RATE_CARD_PRICE", "Le prix de base ou le prix au kilo doit être positif");
        }
        if (r.minimumPrice() != null && weightTo != null) {
            BigDecimal maxPrice = r.basePrice().add(r.pricePerKg().multiply(weightTo));
            if (r.minimumPrice().compareTo(maxPrice) > 0) {
                throw new DomainException("RATE_CARD_MINIMUM",
                        "Le minimum dépasse le prix maximal de la tranche (" + maxPrice.setScale(2, RoundingMode.HALF_EVEN)
                                + " " + currency + ")");
            }
        }
    }

    private static BigDecimal scale(BigDecimal amount) {
        return amount.setScale(Money.SCALE, RoundingMode.HALF_EVEN);
    }

    static RateCardView view(RateCard c, LocalDate today) {
        String state = c.isValidOn(today) ? "ACTIVE" : c.getValidFrom().isAfter(today) ? "SCHEDULED" : "EXPIRED";
        return new RateCardView(c.getId(), c.getServiceOfferId(), c.getOriginZoneId(), c.getDestinationZoneId(),
                c.getWeightFromKg(), c.getWeightToKg(), c.getCurrency(), c.getBasePrice(), c.getPricePerKg(),
                c.getMinimumPrice(), c.getVolumetricDivisor(), PricingJson.surcharges(c.getSurcharges()),
                c.getValidFrom(), c.getValidTo(), state);
    }

    /** Grilles indexées par offre (utilisé par {@link PricingService#plan}). */
    static Map<UUID, List<RateCardView>> byOffer(List<RateCard> list, LocalDate day) {
        Map<UUID, List<RateCardView>> map = new HashMap<>();
        for (RateCard c : list) {
            map.computeIfAbsent(c.getServiceOfferId(), k -> new java.util.ArrayList<>()).add(view(c, day));
        }
        return map;
    }

}
