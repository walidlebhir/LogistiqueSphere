package org.saas.logisphere.marketplace.service;

import org.saas.logisphere.carrier.dto.ZoneView;
import org.saas.logisphere.marketplace.dto.CarrierSearchCriteria;
import org.saas.logisphere.marketplace.dto.CatalogSort;
import org.saas.logisphere.marketplace.dto.PublicCarrierCard;
import org.saas.logisphere.marketplace.dto.PublicOffer;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Règles de filtrage et de tri de la marketplace publique, sans accès base de données (testées unitairement).
 * <p>
 * La recherche porte sur les transporteurs, pas encore sur un trajet précis : le calcul de prix par colis
 * (grilles tarifaires, US-VIS-01 CA2) appartient au module pricing et viendra avec le parcours de réservation.
 */
final class CatalogMatcher {

    /** Longueur maximale du résumé affiché sur une carte. */
    static final int SUMMARY_LENGTH = 220;

    private CatalogMatcher() {
    }

    /**
     * Normalise un texte pour la comparaison : minuscules, sans accents ni espaces superflus
     * (« Fès » = « fes », « Casablanca » = « casablanca »).
     */
    static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String noAccents = Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return noAccents.toLowerCase(Locale.ROOT).strip().replaceAll("\\s+", " ");
    }

    /**
     * Vrai si le transporteur dessert la ville (ou la région) demandée.
     * RG-VIS-02 : une zone {@code excluded = true} qui correspond retire le transporteur, même si une zone plus
     * large (la région) le couvre. Une ville vide ne filtre rien.
     */
    static boolean covers(Collection<ZoneView> zones, String place) {
        String wanted = normalize(place);
        if (wanted.isEmpty()) {
            return true;
        }
        boolean excluded = zones.stream().filter(ZoneView::excluded).anyMatch(z -> matches(z, wanted));
        if (excluded) {
            return false;
        }
        return zones.stream().filter(z -> !z.excluded()).anyMatch(z -> matches(z, wanted));
    }

    private static boolean matches(ZoneView zone, String wanted) {
        return wanted.equals(normalize(zone.city())) || wanted.equals(normalize(zone.region()));
    }

    /** Vrai si la carte (et ses zones) satisfait tous les critères renseignés. */
    static boolean matches(PublicCarrierCard card, String description, Collection<ZoneView> zones,
                           List<PublicOffer> offers, CarrierSearchCriteria criteria) {
        String query = normalize(criteria.query());
        if (!query.isEmpty()
                && !normalize(card.displayName()).contains(query)
                && !normalize(description).contains(query)) {
            return false;
        }
        if (!covers(zones, criteria.city())) {
            return false;
        }
        if (criteria.serviceType() != null && !criteria.serviceType().isBlank()
                && offers.stream().noneMatch(o -> o.serviceType().equalsIgnoreCase(criteria.serviceType().strip()))) {
            return false;
        }
        if (Boolean.TRUE.equals(criteria.homePickup()) && !card.homePickup()) {
            return false;
        }
        if (Boolean.TRUE.equals(criteria.relayDropoff()) && !card.relayDropoff()) {
            return false;
        }
        if (Boolean.TRUE.equals(criteria.cod()) && !card.cod()) {
            return false;
        }
        BigDecimal minRating = criteria.minRating();
        return minRating == null || (card.ratingAvg() != null && card.ratingAvg().compareTo(minRating) >= 0);
    }

    /** Ordre d'affichage ; à égalité, le nom commercial départage (résultat stable d'une page à l'autre). */
    static Comparator<PublicCarrierCard> order(CatalogSort sort) {
        Comparator<PublicCarrierCard> byName = Comparator.comparing(c -> normalize(c.displayName()));
        return switch (sort == null ? CatalogSort.RATING : sort) {
            case NAME -> byName;
            case DELAY -> Comparator.comparing(PublicCarrierCard::minDays,
                    Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(byName);
            case RATING -> Comparator.comparing(PublicCarrierCard::ratingAvg,
                            Comparator.nullsLast(Comparator.<BigDecimal>reverseOrder()))
                    .thenComparing(PublicCarrierCard::ratingCount, Comparator.reverseOrder())
                    .thenComparing(byName);
        };
    }

    /** Résumé d'une description longue, coupé sur un espace et terminé par « … ». */
    static String summary(String description) {
        if (description == null || description.isBlank()) {
            return null;
        }
        String text = description.strip();
        if (text.length() <= SUMMARY_LENGTH) {
            return text;
        }
        int cut = text.lastIndexOf(' ', SUMMARY_LENGTH);
        return text.substring(0, cut > 0 ? cut : SUMMARY_LENGTH).strip() + "…";
    }

    /** Villes et régions desservies (zones non exclues), sans doublon, dans l'ordre des zones. */
    static List<String> servedPlaces(Collection<ZoneView> zones) {
        return zones.stream().filter(z -> !z.excluded())
                .map(z -> z.city() != null && !z.city().isBlank() ? z.city() : z.region())
                .filter(Objects::nonNull).map(String::strip).distinct().toList();
    }
}
