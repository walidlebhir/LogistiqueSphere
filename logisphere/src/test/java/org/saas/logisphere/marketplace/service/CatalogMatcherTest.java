package org.saas.logisphere.marketplace.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.carrier.dto.ZoneView;
import org.saas.logisphere.marketplace.dto.CarrierSearchCriteria;
import org.saas.logisphere.marketplace.dto.CatalogSort;
import org.saas.logisphere.marketplace.dto.PublicCarrierCard;
import org.saas.logisphere.marketplace.dto.PublicOffer;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Filtres et tri de la marketplace publique (spec 01 US-VIS-01/02, RG-VIS-02). */
class CatalogMatcherTest {

    private static ZoneView zone(String region, String city, boolean excluded) {
        return new ZoneView(UUID.randomUUID(), "Zone", "MA", region, city, List.of(), excluded);
    }

    private static PublicCarrierCard card(String name, String rating, int count, Integer minDays,
                                          boolean homePickup, boolean cod) {
        return new PublicCarrierCard(UUID.randomUUID(), name, null, null,
                rating == null ? null : new BigDecimal(rating), count, List.of(), List.of("EXPRESS"), homePickup,
                false, cod, minDays, minDays == null ? null : minDays + 2, List.of(), 1);
    }

    private static PublicOffer offer(String type) {
        return new PublicOffer(UUID.randomUUID(), "Offre", type, "ROAD", "NATIONAL", null, null,
                true, false, false, 1, 2);
    }

    private static CarrierSearchCriteria criteria(String query, String city, String serviceType, Boolean homePickup,
                                                  Boolean cod, String minRating) {
        return new CarrierSearchCriteria(query, city, serviceType, homePickup, null, cod,
                minRating == null ? null : new BigDecimal(minRating), CatalogSort.RATING);
    }

    @Test
    @DisplayName("Recherche par ville : sans accents ni casse, par ville ou par région")
    void coverageIgnoresAccentsAndCase() {
        List<ZoneView> zones = List.of(zone(null, "Fès", false), zone("Casablanca-Settat", null, false));
        assertThat(CatalogMatcher.covers(zones, "fes")).isTrue();
        assertThat(CatalogMatcher.covers(zones, "  CASABLANCA-settat ")).isTrue();
        assertThat(CatalogMatcher.covers(zones, "Agadir")).isFalse();
        assertThat(CatalogMatcher.covers(zones, null)).isTrue();
    }

    @Test
    @DisplayName("RG-VIS-02 : une zone exclue retire le transporteur même si la région le couvre")
    void excludedZoneWins() {
        List<ZoneView> zones = List.of(zone("Souss-Massa", null, false), zone("Souss-Massa", null, true));
        assertThat(CatalogMatcher.covers(zones, "Souss-Massa")).isFalse();

        List<ZoneView> cityExcluded = List.of(zone(null, "Tanger", false), zone(null, "Tétouan", true));
        assertThat(CatalogMatcher.covers(cityExcluded, "Tanger")).isTrue();
        assertThat(CatalogMatcher.covers(cityExcluded, "tetouan")).isFalse();
    }

    @Test
    @DisplayName("US-VIS-02 CA1 : filtres texte, type de service, collecte, COD et note minimale")
    void filtersAreCombined() {
        List<ZoneView> zones = List.of(zone(null, "Rabat", false));
        PublicCarrierCard atlas = card("Atlas Express", "4.50", 10, 1, true, false);
        List<PublicOffer> offers = List.of(offer("EXPRESS"));

        assertThat(CatalogMatcher.matches(atlas, "Messagerie", zones, offers, CarrierSearchCriteria.none())).isTrue();
        assertThat(CatalogMatcher.matches(atlas, "Messagerie express", zones, offers,
                criteria("messagerie", "Rabat", "express", true, null, "4"))).isTrue();
        assertThat(CatalogMatcher.matches(atlas, null, zones, offers,
                criteria("inconnu", null, null, null, null, null))).isFalse();
        assertThat(CatalogMatcher.matches(atlas, null, zones, offers,
                criteria(null, null, "FREIGHT", null, null, null))).isFalse();
        assertThat(CatalogMatcher.matches(atlas, null, zones, offers,
                criteria(null, null, null, null, true, null))).isFalse();
        assertThat(CatalogMatcher.matches(atlas, null, zones, offers,
                criteria(null, null, null, null, null, "4.6"))).isFalse();
        // Un transporteur sans avis ne passe pas un filtre de note minimale.
        PublicCarrierCard noRating = card("Nouveau", null, 0, 2, true, true);
        assertThat(CatalogMatcher.matches(noRating, null, zones, offers,
                criteria(null, null, null, null, null, "1"))).isFalse();
    }

    @Test
    @DisplayName("Tri : note décroissante (sans note en dernier), délai croissant, nom")
    void ordering() {
        PublicCarrierCard a = card("Atlas", "4.50", 10, 2, false, false);
        PublicCarrierCard b = card("Badr", "4.80", 3, 1, false, false);
        PublicCarrierCard c = card("Chergui", null, 0, null, false, false);

        assertThat(List.of(c, a, b).stream().sorted(CatalogMatcher.order(CatalogSort.RATING)).toList())
                .containsExactly(b, a, c);
        assertThat(List.of(c, a, b).stream().sorted(CatalogMatcher.order(CatalogSort.DELAY)).toList())
                .containsExactly(b, a, c);
        assertThat(List.of(c, b, a).stream().sorted(CatalogMatcher.order(CatalogSort.NAME)).toList())
                .containsExactly(a, b, c);
    }

    @Test
    @DisplayName("Résumé de description et villes desservies")
    void summaryAndPlaces() {
        assertThat(CatalogMatcher.summary(null)).isNull();
        assertThat(CatalogMatcher.summary("Court")).isEqualTo("Court");
        String longText = "mot ".repeat(100);
        assertThat(CatalogMatcher.summary(longText)).endsWith("…").hasSizeLessThanOrEqualTo(CatalogMatcher.SUMMARY_LENGTH + 1);

        assertThat(CatalogMatcher.servedPlaces(List.of(zone(null, "Rabat", false), zone("Oriental", null, false),
                zone(null, "Rabat", false), zone(null, "Oujda", true)))).containsExactly("Rabat", "Oriental");
    }
}
