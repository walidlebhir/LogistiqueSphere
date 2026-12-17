package org.saas.logisphere.marketplace.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.saas.logisphere.marketplace.dto.CarrierSearchCriteria;
import org.saas.logisphere.marketplace.dto.CatalogSort;
import org.saas.logisphere.marketplace.dto.PublicCarrierCard;
import org.saas.logisphere.marketplace.dto.PublicCarrierDetail;
import org.saas.logisphere.marketplace.service.MarketplaceService;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.web.PageResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Marketplace publique des entreprises de livraison, sous {@code /api/v1/public/marketplace}.
 * <p>
 * Accessible <b>sans authentification</b> (visiteur, spec 01) et utilisée aussi par le client particulier
 * (spec 02) et le client professionnel (spec 03) pour comparer puis choisir un transporteur.
 * Lecture seule ; ne renvoie que des données publiques (voir {@link MarketplaceService}).
 */
@RestController
@RequestMapping("/api/v1/public/marketplace")
class MarketplaceCatalogController {

    private static final int MAX_TEXT = 100;

    private final MarketplaceService marketplace;

    MarketplaceCatalogController(MarketplaceService marketplace) {
        this.marketplace = marketplace;
    }

    @Operation(summary = "Rechercher des transporteurs",
            description = "Transporteurs PUBLISHED dont l'entreprise est active (RG-VIS-01). Filtres : texte, ville "
                    + "ou région desservie (zones exclues respectées, RG-VIS-02), type de service, collecte à domicile, "
                    + "dépôt relais, paiement à la livraison, note minimale. Tri : RATING (défaut), DELAY, NAME.")
    @GetMapping("/carriers")
    PageResponse<PublicCarrierCard> search(@RequestParam(required = false) String q,
                                           @RequestParam(required = false) String city,
                                           @RequestParam(required = false) String serviceType,
                                           @RequestParam(required = false) Boolean homePickup,
                                           @RequestParam(required = false) Boolean relayDropoff,
                                           @RequestParam(required = false) Boolean cod,
                                           @RequestParam(required = false) BigDecimal minRating,
                                           @RequestParam(defaultValue = "RATING") CatalogSort sort,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        if (minRating != null && (minRating.signum() < 0 || minRating.compareTo(BigDecimal.valueOf(5)) > 0)) {
            throw new DomainException("La note minimale doit être comprise entre 0 et 5");
        }
        return marketplace.search(new CarrierSearchCriteria(bounded(q), bounded(city), bounded(serviceType),
                homePickup, relayDropoff, cod, minRating, sort), page, size);
    }

    @Operation(summary = "Fiche publique d'un transporteur",
            description = "Description, contacts publics, horaires, conditions générales, zones, offres publiées, "
                    + "capacités de flotte agrégées (sans véhicule individuel) et avis approuvés.")
    @ApiResponse(responseCode = "404", description = "Transporteur inconnu, non publié ou entreprise inactive")
    @GetMapping("/carriers/{carrierId}")
    PublicCarrierDetail carrier(@PathVariable UUID carrierId) {
        return marketplace.carrier(carrierId);
    }

    /** Coupe les textes de recherche trop longs (une recherche n'a pas besoin de plus de 100 caractères). */
    private static String bounded(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String v = value.strip();
        return v.length() > MAX_TEXT ? v.substring(0, MAX_TEXT) : v;
    }
}
