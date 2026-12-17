package org.saas.logisphere.pricing.service;

import org.saas.logisphere.carrier.dto.ZoneView;
import org.saas.logisphere.marketplace.dto.OfferTerms;
import org.saas.logisphere.pricing.dto.ParcelSpec;
import org.saas.logisphere.pricing.dto.Place;
import org.saas.logisphere.pricing.dto.PriceLine;
import org.saas.logisphere.pricing.dto.QuoteBreakdown;
import org.saas.logisphere.pricing.dto.RateCardView;
import org.saas.logisphere.pricing.dto.Surcharges;
import org.saas.logisphere.shared.domain.Money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Moteur de calcul du devis (spec 05 « Algorithme de calcul du devis », RG-TR-30 à 32), sans accès base : il reçoit
 * les grilles et les zones déjà chargées. Testé unitairement.
 * <pre>
 * poids_volumetrique = (L × l × h) / volumetric_divisor           (si la grille a un diviseur)
 * poids_taxable      = max(poids_reel, poids_volumetrique)
 * base               = max(minimum_price, base_price + price_per_kg × poids_taxable)
 * supplements        = carburant % de base + zone + fragile + samedi
 * options            = assurance % de la valeur déclarée (si demandée)
 * taxes              = TVA × (base + supplements + options)
 * total              = base + supplements + options + taxes − remises
 * </pre>
 * Choix de la grille : zones d'origine et de destination compatibles (une zone nulle couvre tout), tranche de poids
 * contenant le poids taxable ; la grille la plus précise l'emporte (deux zones &gt; une &gt; aucune), puis la plus
 * récente. Une zone exclue qui correspond au lieu rend le trajet non desservi (RG-VIS-02).
 */
final class QuoteCalculator {

    static final String OUT_OF_ZONE = "OUT_OF_ZONE";
    static final String NO_RATE = "NO_RATE";
    static final String LIMITS_EXCEEDED = "LIMITS_EXCEEDED";
    static final String INTERNATIONAL_NOT_OFFERED = "INTERNATIONAL_NOT_OFFERED";

    private QuoteCalculator() {
    }

    /** Résultat : un prix, ou le motif pour lequel l'offre ne peut pas chiffrer ce colis. */
    record Result(QuoteBreakdown breakdown, RateCardView card, String unavailableReason) {

        static Result unavailable(String reason) {
            return new Result(null, null, reason);
        }

        boolean priced() {
            return breakdown != null;
        }
    }

    static Result price(OfferTerms offer, List<RateCardView> cards, List<ZoneView> zones, Place origin,
                        Place destination, ParcelSpec parcel, BigDecimal vatRate, LocalDate today) {
        if (!offer.accepts(parcel.weightKg(), parcel.longestSideCm())) {
            return Result.unavailable(LIMITS_EXCEEDED);
        }
        boolean international = !normalize(origin.countryCode()).equals(normalize(destination.countryCode()));
        if (international && "NATIONAL".equals(offer.scope())) {
            return Result.unavailable(INTERNATIONAL_NOT_OFFERED);
        }
        Optional<Set<UUID>> originZones = matchingZones(zones, origin);
        Optional<Set<UUID>> destinationZones = matchingZones(zones, destination);
        if (originZones.isEmpty() || destinationZones.isEmpty()) {
            return Result.unavailable(OUT_OF_ZONE);
        }
        Optional<Candidate> best = cards.stream()
                .filter(c -> c.serviceOfferId().equals(offer.id()))
                .filter(c -> isValidOn(c, today))
                .filter(c -> c.originZoneId() == null || originZones.get().contains(c.originZoneId()))
                .filter(c -> c.destinationZoneId() == null || destinationZones.get().contains(c.destinationZoneId()))
                .map(c -> new Candidate(c, chargeableWeight(c, parcel)))
                .filter(Candidate::coversWeight)
                .max(Comparator.comparingInt((Candidate c) -> specificity(c.card()))
                        .thenComparing(c -> c.card().validFrom()));
        if (best.isEmpty()) {
            return Result.unavailable(NO_RATE);
        }
        return new Result(compute(offer.id(), best.get(), parcel, vatRate, today), best.get().card(), null);
    }

    // ---------------------------------------------------------------- Calcul

    private record Candidate(RateCardView card, Weights weights) {

        boolean coversWeight() {
            BigDecimal w = weights.chargeable();
            return w.compareTo(card.weightFromKg()) >= 0
                    && (card.weightToKg() == null || w.compareTo(card.weightToKg()) < 0);
        }
    }

    record Weights(BigDecimal real, BigDecimal volumetric, BigDecimal chargeable) {
    }

    static Weights chargeableWeight(RateCardView card, ParcelSpec parcel) {
        BigDecimal real = parcel.weightKg().setScale(3, RoundingMode.CEILING);
        BigDecimal volumetric = BigDecimal.ZERO.setScale(3);
        if (card.volumetricDivisor() != null && parcel.lengthCm() != null && parcel.widthCm() != null
                && parcel.heightCm() != null) {
            volumetric = parcel.lengthCm().multiply(parcel.widthCm()).multiply(parcel.heightCm())
                    .divide(BigDecimal.valueOf(card.volumetricDivisor()), 3, RoundingMode.CEILING);
        }
        return new Weights(real, volumetric, real.max(volumetric));
    }

    private static QuoteBreakdown compute(UUID offerId, Candidate candidate, ParcelSpec parcel, BigDecimal vatRate,
                                          LocalDate today) {
        RateCardView card = candidate.card();
        String currency = card.currency();
        Weights w = candidate.weights();
        List<PriceLine> lines = new ArrayList<>();

        BigDecimal rawBase = card.basePrice().add(card.pricePerKg().multiply(w.chargeable()))
                .setScale(Money.SCALE, RoundingMode.HALF_EVEN);
        if (card.minimumPrice() != null && rawBase.compareTo(card.minimumPrice()) < 0) {
            rawBase = card.minimumPrice();
        }
        Money base = new Money(rawBase, currency);
        lines.add(new PriceLine("BASE", "FREIGHT", base.amount()));

        Surcharges s = card.surcharges() == null ? Surcharges.none() : card.surcharges();
        Money surcharges = Money.zero(currency);
        surcharges = addLine(lines, surcharges, "SURCHARGE", "FUEL",
                s.fuelPercent() == null ? null : base.percentage(s.fuelPercent()));
        surcharges = addLine(lines, surcharges, "SURCHARGE", "REMOTE_AREA", money(s.remoteAreaAmount(), currency));
        if (parcel.fragile()) {
            surcharges = addLine(lines, surcharges, "SURCHARGE", "FRAGILE", money(s.fragileAmount(), currency));
        }
        LocalDate pickup = parcel.pickupDate() == null ? today : parcel.pickupDate();
        if (pickup.getDayOfWeek() == DayOfWeek.SATURDAY) {
            surcharges = addLine(lines, surcharges, "SURCHARGE", "SATURDAY", money(s.saturdayAmount(), currency));
        }

        Money options = Money.zero(currency);
        if (parcel.insured() && parcel.declaredValue() != null && s.insurancePercent() != null) {
            Money declared = new Money(parcel.declaredValue().setScale(Money.SCALE, RoundingMode.HALF_EVEN), currency);
            options = addLine(lines, options, "OPTION", "INSURANCE", declared.percentage(s.insurancePercent()));
        }

        BigDecimal rate = vatRate == null ? BigDecimal.ZERO : vatRate;
        Money taxable = base.add(surcharges).add(options);
        Money tax = taxable.percentage(rate.multiply(BigDecimal.valueOf(100)));
        if (tax.amount().signum() > 0) {
            lines.add(new PriceLine("TAX", "VAT", tax.amount()));
        }
        Money discount = Money.zero(currency);
        Money total = taxable.add(tax).subtract(discount);
        return new QuoteBreakdown(offerId, card.id(), w.real(), w.volumetric(), w.chargeable(), base.amount(),
                surcharges.amount(), options.amount(), tax.amount(), discount.amount(), total.amount(), currency,
                rate, List.copyOf(lines));
    }

    private static Money addLine(List<PriceLine> lines, Money sum, String category, String code, Money amount) {
        if (amount == null || amount.amount().signum() == 0) {
            return sum;
        }
        lines.add(new PriceLine(category, code, amount.amount()));
        return sum.add(amount);
    }

    private static Money money(BigDecimal amount, String currency) {
        return amount == null ? null : new Money(amount.setScale(Money.SCALE, RoundingMode.HALF_EVEN), currency);
    }

    private static int specificity(RateCardView card) {
        return (card.originZoneId() == null ? 0 : 1) + (card.destinationZoneId() == null ? 0 : 1);
    }

    static boolean isValidOn(RateCardView card, LocalDate day) {
        return !day.isBefore(card.validFrom()) && (card.validTo() == null || !day.isAfter(card.validTo()));
    }

    // ---------------------------------------------------------------- Zones

    /**
     * Zones (non exclues) du transporteur qui contiennent le lieu ; vide (Optional.empty) si le lieu n'est pas
     * desservi : aucune zone ne le contient, ou une zone exclue le contient (elle prime, RG-VIS-02).
     */
    static Optional<Set<UUID>> matchingZones(Collection<ZoneView> zones, Place place) {
        if (zones.stream().filter(ZoneView::excluded).anyMatch(z -> contains(z, place))) {
            return Optional.empty();
        }
        Set<UUID> ids = zones.stream().filter(z -> !z.excluded()).filter(z -> contains(z, place))
                .map(ZoneView::id).collect(Collectors.toUnmodifiableSet());
        return ids.isEmpty() ? Optional.empty() : Optional.of(ids);
    }

    /**
     * Une zone contient un lieu si le pays correspond (quand la zone en précise un) et si : sa ville correspond, ou sa
     * région correspond à la ville ou à la région du lieu, ou le code postal figure dans sa liste ; une zone sans
     * ville, région ni code postal couvre tout le pays.
     */
    static boolean contains(ZoneView zone, Place place) {
        String country = normalize(zone.countryCode());
        if (!country.isEmpty() && !country.equals(normalize(place.countryCode()))) {
            return false;
        }
        String city = normalize(place.city());
        String region = normalize(place.region());
        String zoneCity = normalize(zone.city());
        String zoneRegion = normalize(zone.region());
        List<String> postalCodes = zone.postalCodes() == null ? List.of() : zone.postalCodes();
        if (zoneCity.isEmpty() && zoneRegion.isEmpty() && postalCodes.isEmpty()) {
            return true;
        }
        if (!zoneCity.isEmpty() && zoneCity.equals(city)) {
            return true;
        }
        if (!zoneRegion.isEmpty() && (zoneRegion.equals(region) || zoneRegion.equals(city))) {
            return true;
        }
        String postal = normalize(place.postalCode()).replace(" ", "");
        return !postal.isEmpty() && postalCodes.stream().filter(Objects::nonNull)
                .anyMatch(p -> normalize(p).replace(" ", "").equals(postal));
    }

    /** Minuscules, sans accents ni espaces superflus (« Fès » = « fes »). */
    static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String noAccents = Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return noAccents.toLowerCase(Locale.ROOT).strip().replaceAll("\\s+", " ");
    }
}
