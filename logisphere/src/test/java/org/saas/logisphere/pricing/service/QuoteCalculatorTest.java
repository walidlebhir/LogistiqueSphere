package org.saas.logisphere.pricing.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.carrier.dto.ZoneView;
import org.saas.logisphere.marketplace.dto.OfferTerms;
import org.saas.logisphere.pricing.dto.ParcelSpec;
import org.saas.logisphere.pricing.dto.Place;
import org.saas.logisphere.pricing.dto.PriceLine;
import org.saas.logisphere.pricing.dto.RateCardView;
import org.saas.logisphere.pricing.dto.Surcharges;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Algorithme de devis (spec 05 US-COM-04, RG-TR-30 à 32) et choix de la grille selon les zones (RG-VIS-02). */
class QuoteCalculatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 16); // un mercredi
    private static final BigDecimal VAT = new BigDecimal("0.20");
    private static final UUID TENANT = UUID.randomUUID();
    private static final UUID OFFER = UUID.randomUUID();

    private static final ZoneView CASA = zone("Casablanca", null, false);
    private static final ZoneView RABAT = zone("Rabat", null, false);
    private static final ZoneView SOUSS = new ZoneView(UUID.randomUUID(), "Souss", "MA", "Souss-Massa", null, List.of(),
            false);
    private static final ZoneView TIZNIT_EXCLUDED = zone("Tiznit", null, true);
    private static final List<ZoneView> ZONES = List.of(CASA, RABAT, SOUSS, TIZNIT_EXCLUDED);

    private static ZoneView zone(String city, String region, boolean excluded) {
        return new ZoneView(UUID.randomUUID(), city, "MA", region, city, List.of(), excluded);
    }

    private static OfferTerms offer(String scope, String maxWeight) {
        return new OfferTerms(OFFER, TENANT, UUID.randomUUID(), "Atlas", "Express 24h", "EXPRESS", "ROAD", scope,
                maxWeight == null ? null : new BigDecimal(maxWeight), new BigDecimal("150"), true, false, true, null,
                "MAD", 1, 2, false, 24, true);
    }

    private static RateCardView card(UUID origin, UUID destination, String from, String to, String base,
                                     String perKg, String minimum, Integer divisor, Surcharges s, LocalDate validFrom) {
        return new RateCardView(UUID.randomUUID(), OFFER, origin, destination, new BigDecimal(from),
                to == null ? null : new BigDecimal(to), "MAD", new BigDecimal(base), new BigDecimal(perKg),
                minimum == null ? null : new BigDecimal(minimum), divisor, s, validFrom, null, "ACTIVE");
    }

    private static Place place(String city) {
        return new Place(city, null, null, "MA");
    }

    private static ParcelSpec parcel(String kg, String l, String w, String h) {
        return new ParcelSpec(new BigDecimal(kg), l == null ? null : new BigDecimal(l),
                w == null ? null : new BigDecimal(w), h == null ? null : new BigDecimal(h), false, null, false, null);
    }

    @Test
    @DisplayName("Exemple de la spec : poids taxable = max(réel, volumétrique), base + prix/kg, TVA 20 %")
    void computesVolumetricWeightAndTotal() {
        RateCardView c = card(CASA.id(), RABAT.id(), "0", "30", "25.00", "4.00", null, 5000, null, TODAY);
        // 40 × 30 × 25 / 5000 = 6 kg volumétriques > 3 kg réels
        QuoteCalculator.Result r = QuoteCalculator.price(offer("NATIONAL", "30"), List.of(c), ZONES, place("Casablanca"),
                place("Rabat"), parcel("3", "40", "30", "25"), VAT, TODAY);

        assertThat(r.priced()).isTrue();
        assertThat(r.breakdown().volumetricWeightKg()).isEqualByComparingTo("6");
        assertThat(r.breakdown().chargeableWeightKg()).isEqualByComparingTo("6");
        assertThat(r.breakdown().base()).isEqualByComparingTo("49.00");      // 25 + 4 × 6
        assertThat(r.breakdown().tax()).isEqualByComparingTo("9.80");        // 20 % de 49
        assertThat(r.breakdown().total()).isEqualByComparingTo("58.80");
        assertThat(r.breakdown().currency()).isEqualTo("MAD");
    }

    @Test
    @DisplayName("Minimum de perception, suppléments carburant %, fragile, samedi, assurance en option")
    void appliesMinimumSurchargesAndOptions() {
        Surcharges s = new Surcharges(new BigDecimal("10"), new BigDecimal("5"), new BigDecimal("7.50"),
                new BigDecimal("12"), new BigDecimal("1"));
        RateCardView c = card(null, null, "0", null, "10.00", "1.00", "40.00", null, s, TODAY);
        LocalDate saturday = LocalDate.of(2026, 12, 19);
        ParcelSpec p = new ParcelSpec(new BigDecimal("2"), null, null, null, true, new BigDecimal("1000"), true,
                saturday);

        QuoteCalculator.Result r = QuoteCalculator.price(offer("NATIONAL", null), List.of(c), ZONES,
                place("Casablanca"), place("Rabat"), p, VAT, TODAY);

        assertThat(r.breakdown().base()).isEqualByComparingTo("40.00");        // 12 < minimum 40
        // carburant 10 % de 40 = 4 ; zone 5 ; fragile 7,50 ; samedi 12 → 28,50
        assertThat(r.breakdown().surcharges()).isEqualByComparingTo("28.50");
        assertThat(r.breakdown().options()).isEqualByComparingTo("10.00");     // 1 % de 1000
        assertThat(r.breakdown().tax()).isEqualByComparingTo("15.70");         // 20 % de 78,50
        assertThat(r.breakdown().total()).isEqualByComparingTo("94.20");
        assertThat(r.breakdown().lines()).extracting(PriceLine::code)
                .containsExactly("FREIGHT", "FUEL", "REMOTE_AREA", "FRAGILE", "SATURDAY", "INSURANCE", "VAT");
    }

    @Test
    @DisplayName("La grille la plus précise (deux zones) l'emporte sur une grille générale")
    void mostSpecificCardWins() {
        RateCardView general = card(null, null, "0", null, "50.00", "1.00", null, null, null, TODAY);
        RateCardView specific = card(CASA.id(), RABAT.id(), "0", null, "20.00", "1.00", null, null, null, TODAY);
        QuoteCalculator.Result r = QuoteCalculator.price(offer("NATIONAL", null), List.of(general, specific), ZONES,
                place("casablanca"), place("RABAT"), parcel("1", null, null, null), VAT, TODAY);
        assertThat(r.card().id()).isEqualTo(specific.id());
    }

    @Test
    @DisplayName("RG-VIS-02 : une ville exclue n'est pas desservie, même si sa région est couverte")
    void excludedZoneIsNotServed() {
        RateCardView c = card(null, null, "0", null, "20.00", "1.00", null, null, null, TODAY);
        QuoteCalculator.Result tiznit = QuoteCalculator.price(offer("NATIONAL", null), List.of(c), ZONES,
                place("Casablanca"), new Place("Tiznit", "Souss-Massa", null, "MA"), parcel("1", null, null, null),
                VAT, TODAY);
        QuoteCalculator.Result agadir = QuoteCalculator.price(offer("NATIONAL", null), List.of(c), ZONES,
                place("Casablanca"), new Place("Agadir", "Souss-Massa", null, "MA"), parcel("1", null, null, null),
                VAT, TODAY);
        assertThat(tiznit.unavailableReason()).isEqualTo(QuoteCalculator.OUT_OF_ZONE);
        assertThat(agadir.priced()).isTrue();
    }

    @Test
    @DisplayName("Motifs d'indisponibilité : limites de l'offre, poids hors tranches, international sur offre nationale")
    void unavailableReasons() {
        RateCardView upTo10 = card(null, null, "0", "10", "20.00", "1.00", null, null, null, TODAY);
        assertThat(QuoteCalculator.price(offer("NATIONAL", "5"), List.of(upTo10), ZONES, place("Casablanca"),
                place("Rabat"), parcel("8", null, null, null), VAT, TODAY).unavailableReason())
                .isEqualTo(QuoteCalculator.LIMITS_EXCEEDED);
        assertThat(QuoteCalculator.price(offer("NATIONAL", null), List.of(upTo10), ZONES, place("Casablanca"),
                place("Rabat"), parcel("12", null, null, null), VAT, TODAY).unavailableReason())
                .isEqualTo(QuoteCalculator.NO_RATE);
        assertThat(QuoteCalculator.price(offer("NATIONAL", null), List.of(upTo10), ZONES, place("Casablanca"),
                new Place("Paris", null, null, "FR"), parcel("1", null, null, null), VAT, TODAY).unavailableReason())
                .isEqualTo(QuoteCalculator.INTERNATIONAL_NOT_OFFERED);
    }

    @Test
    @DisplayName("Une grille future ou terminée ne s'applique pas ; tranche [de, à[ : la borne haute est exclue")
    void validityAndWeightBounds() {
        RateCardView future = card(null, null, "0", null, "20.00", "1.00", null, null, null, TODAY.plusDays(1));
        assertThat(QuoteCalculator.price(offer("NATIONAL", null), List.of(future), ZONES, place("Casablanca"),
                place("Rabat"), parcel("1", null, null, null), VAT, TODAY).unavailableReason())
                .isEqualTo(QuoteCalculator.NO_RATE);

        RateCardView first = card(null, null, "0", "5", "20.00", "0", null, null, null, TODAY);
        RateCardView second = card(null, null, "5", null, "35.00", "0", null, null, null, TODAY);
        assertThat(QuoteCalculator.price(offer("NATIONAL", null), List.of(first, second), ZONES, place("Casablanca"),
                place("Rabat"), parcel("5", null, null, null), VAT, TODAY).card().id()).isEqualTo(second.id());
    }

    @Test
    @DisplayName("Zones : ville sans accent ni casse, code postal, ou pays entier")
    void zoneMatching() {
        ZoneView fes = zone("Fès", null, false);
        ZoneView postal = new ZoneView(UUID.randomUUID(), "Maarif", "MA", null, null, List.of("20330"), false);
        ZoneView country = new ZoneView(UUID.randomUUID(), "Maroc", "MA", null, null, List.of(), false);
        assertThat(QuoteCalculator.contains(fes, place("fes"))).isTrue();
        assertThat(QuoteCalculator.contains(postal, new Place("Casablanca", null, "20 330", "MA"))).isTrue();
        assertThat(QuoteCalculator.contains(country, place("Oujda"))).isTrue();
        assertThat(QuoteCalculator.contains(country, new Place("Paris", null, null, "FR"))).isFalse();
    }
}
