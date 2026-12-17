package org.saas.logisphere.pricing.service;

import org.saas.logisphere.carrier.service.CarrierService;
import org.saas.logisphere.marketplace.dto.OfferTerms;
import org.saas.logisphere.marketplace.service.OfferService;
import org.saas.logisphere.pricing.dto.IssuedQuote;
import org.saas.logisphere.pricing.dto.OfferEstimate;
import org.saas.logisphere.pricing.dto.ParcelSpec;
import org.saas.logisphere.pricing.dto.Place;
import org.saas.logisphere.pricing.dto.QuoteAccepted;
import org.saas.logisphere.pricing.dto.QuoteBreakdown;
import org.saas.logisphere.pricing.dto.QuotePlan;
import org.saas.logisphere.pricing.dto.SimulationRequest;
import org.saas.logisphere.pricing.infrastructure.entity.Quote;
import org.saas.logisphere.pricing.infrastructure.entity.QuoteAmounts;
import org.saas.logisphere.pricing.infrastructure.repository.QuoteRepository;
import org.saas.logisphere.pricing.infrastructure.repository.RateCardRepository;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Money;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Calcul des prix et émission des devis (spec 02 US-CLI-05, spec 01 US-VIS-01, spec 03 US-B2B-04 CA3).
 * <ul>
 *   <li>{@link #plan} précharge grilles et zones pour N offres en deux requêtes ; {@link #estimate} et
 *   {@link #issueAcceptedQuote} réutilisent ce plan pour chaque colis (aucune requête par ligne : pas de N+1).</li>
 *   <li>Estimation publique : calcul à la volée, rien n'est enregistré (US-VIS-01 CA3).</li>
 *   <li>Devis de réservation : enregistré, figé (montants et snapshot JSON, RG-TR-33) et accepté dans la
 *   transaction de la réservation (propagation MANDATORY : jamais appelé seul).</li>
 * </ul>
 * TVA : {@code logisphere.pricing.vat-rate} (20 % par défaut, TVA marocaine) ; validité des devis :
 * {@code logisphere.pricing.quote-validity} (24 h par défaut, US-CLI-05 CA2 [À CLARIFIER]).
 */
@Service
@Transactional(readOnly = true)
public class PricingService {

    private final RateCardRepository cards;
    private final QuoteRepository quotes;
    private final OfferService offers;
    private final CarrierService carriers;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final BigDecimal vatRate;
    private final Duration quoteValidity;

    PricingService(RateCardRepository cards, QuoteRepository quotes, OfferService offers, CarrierService carriers,
                   ApplicationEventPublisher events, Clock clock,
                   @Value("${logisphere.pricing.vat-rate:0.20}") BigDecimal vatRate,
                   @Value("${logisphere.pricing.quote-validity:PT24H}") Duration quoteValidity) {
        this.cards = cards;
        this.quotes = quotes;
        this.offers = offers;
        this.carriers = carriers;
        this.events = events;
        this.clock = clock;
        this.vatRate = vatRate;
        this.quoteValidity = quoteValidity;
    }

    /** Précharge les grilles valides le jour {@code day} et les zones des transporteurs des offres données. */
    public QuotePlan plan(Collection<OfferTerms> offerTerms, LocalDate day) {
        if (offerTerms.isEmpty()) {
            return new QuotePlan(day, Map.of(), Map.of());
        }
        List<UUID> offerIds = offerTerms.stream().map(OfferTerms::id).distinct().toList();
        List<UUID> tenantIds = offerTerms.stream().map(OfferTerms::tenantId).distinct().toList();
        return new QuotePlan(day, RateCardService.byOffer(cards.findValidOn(offerIds, day), day),
                carriers.publicCoverageZones(tenantIds));
    }

    /** Estimation (sans enregistrement) d'une offre pour un colis et un trajet. */
    public OfferEstimate estimate(QuotePlan plan, OfferTerms offer, Place origin, Place destination,
                                  ParcelSpec parcel) {
        QuoteCalculator.Result result = price(plan, offer, origin, destination, parcel);
        return new OfferEstimate(offer.id(), offer.name(), offer.carrierId(), offer.tenantId(), offer.carrierName(),
                offer.serviceType(), offer.transportMode(), offer.estimatedDaysMin(), offer.estimatedDaysMax(),
                offer.homePickup(), offer.relayDropoff(), offer.codAllowed(), offer.autoAccept(),
                result.breakdown(), result.unavailableReason());
    }

    /**
     * Compare des offres : chiffrées d'abord, de la moins chère à la plus chère, puis les indisponibles
     * (avec leur motif). Le plan doit couvrir toutes les offres.
     */
    public List<OfferEstimate> compare(QuotePlan plan, Collection<OfferTerms> offerTerms, Place origin,
                                       Place destination, ParcelSpec parcel) {
        return offerTerms.stream().map(o -> estimate(plan, o, origin, destination, parcel))
                .sorted(Comparator.comparing((OfferEstimate e) -> !e.available())
                        .thenComparing(e -> e.available() ? e.price().total() : BigDecimal.ZERO)
                        .thenComparing(e -> e.estimatedDaysMin() == null ? Integer.MAX_VALUE : e.estimatedDaysMin()))
                .toList();
    }

    /**
     * Estimation publique sur la fiche d'un transporteur (US-VIS-01 : visiteur, sans compte). Prix TTC, rien n'est
     * enregistré (CA3) ; seules les offres publiées d'un transporteur visible sont chiffrées.
     */
    public List<OfferEstimate> estimateForCarrier(UUID carrierId, SimulationRequest request) {
        List<OfferTerms> carrierOffers = offers.listBookableOffersOfCarrier(carrierId);
        LocalDate today = LocalDate.now(clock);
        return compare(plan(carrierOffers, today), carrierOffers, request.origin(), request.destination(),
                request.parcel());
    }

    /**
     * Émet et accepte le devis d'une réservation, dans la transaction de l'appelant (module booking). Le devis
     * garde le détail figé (RG-TR-33) ; un trajet ou un colis non chiffrable lève 422 avec le motif.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public IssuedQuote issueAcceptedQuote(QuotePlan plan, OfferTerms offer, Place origin, Place destination,
                                          ParcelSpec parcel, UUID customerId) {
        QuoteCalculator.Result result = price(plan, offer, origin, destination, parcel);
        if (!result.priced()) {
            throw new DomainException(result.unavailableReason(),
                    "L'offre « " + offer.name() + " » ne peut pas transporter ce colis vers " + destination.city());
        }
        QuoteBreakdown b = result.breakdown();
        Instant now = clock.instant();
        String currency = b.currency();
        QuoteAmounts amounts = new QuoteAmounts(new Money(b.base(), currency), new Money(b.surcharges(), currency),
                new Money(b.options(), currency), new Money(b.tax(), currency), new Money(b.discount(), currency));
        String snapshot = PricingJson.write(snapshot(offer, result, origin, destination, now));
        Quote quote = Quote.issue(new Quote.Issue(customerId, offer.tenantId(), offer.id(), result.card().id(), null,
                null, 1, b.realWeightKg(), b.volumetricWeightKg(), b.chargeableWeightKg(), amounts, null, null, null,
                now.plus(quoteValidity), false, snapshot));
        quote.accept(customerId, now);
        quotes.save(quote);
        events.publishEvent(new QuoteAccepted(quote.getId(), offer.tenantId(), customerId, b.total(), currency, now));
        return new IssuedQuote(quote.getId(), b, quote.getValidUntil(), snapshot);
    }

    // ---------------------------------------------------------------- Interne

    QuoteCalculator.Result price(QuotePlan plan, OfferTerms offer, Place origin, Place destination,
                                 ParcelSpec parcel) {
        return QuoteCalculator.price(offer, plan.cardsOf(offer.id()), plan.zonesOf(offer.tenantId()), origin,
                destination, parcel, vatRate, plan.day());
    }

    /** Snapshot lisible du calcul : offre, grille appliquée, poids, lignes de prix, trajet, taux de TVA. */
    private static Map<String, Object> snapshot(OfferTerms offer, QuoteCalculator.Result result, Place origin,
                                                Place destination, Instant at) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("computedAt", at.toString());
        s.put("offer", Map.of("id", offer.id().toString(), "name", offer.name(), "serviceType", offer.serviceType()));
        s.put("rateCard", result.card());
        s.put("origin", origin);
        s.put("destination", destination);
        s.put("breakdown", result.breakdown());
        return s;
    }
}
