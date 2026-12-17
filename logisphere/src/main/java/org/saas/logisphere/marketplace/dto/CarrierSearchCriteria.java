package org.saas.logisphere.marketplace.dto;

import java.math.BigDecimal;

/**
 * Critères de recherche de la marketplace publique (US-VIS-01/02, US-CLI-04). Tous les champs sont facultatifs.
 *
 * @param query        texte libre cherché dans le nom commercial et la description
 * @param city         ville (ou région) à desservir : la zone de couverture doit la contenir (RG-VIS-02)
 * @param serviceType  type de service proposé par au moins une offre publiée (EXPRESS, STANDARD…)
 * @param homePickup   vrai : au moins une offre propose la collecte à domicile
 * @param relayDropoff vrai : au moins une offre propose le dépôt en point relais
 * @param cod          vrai : au moins une offre accepte le paiement à la livraison
 * @param minRating    note moyenne minimale (1 à 5)
 * @param sort         ordre des résultats (RATING par défaut)
 */
public record CarrierSearchCriteria(String query, String city, String serviceType, Boolean homePickup,
                                    Boolean relayDropoff, Boolean cod, BigDecimal minRating, CatalogSort sort) {

    /** Critères vides : tous les transporteurs publiés, triés par note. */
    public static CarrierSearchCriteria none() {
        return new CarrierSearchCriteria(null, null, null, null, null, null, null, CatalogSort.RATING);
    }
}
