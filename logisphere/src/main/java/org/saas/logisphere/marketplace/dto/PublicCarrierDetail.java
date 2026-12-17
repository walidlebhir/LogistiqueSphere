package org.saas.logisphere.marketplace.dto;

import org.saas.logisphere.carrier.dto.OpeningSlot;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Fiche publique d'un transporteur (US-VIS-03) : description, contacts publics, horaires, conditions générales,
 * zones, offres publiées, capacités de flotte agrégées et avis approuvés. Aucune donnée privée n'y figure.
 */
public record PublicCarrierDetail(UUID id, String legalName, String displayName, String logoUrl, String description,
                                  String publicEmail, String publicPhone, List<OpeningSlot> openingHours,
                                  String terms, BigDecimal ratingAvg, int ratingCount, List<PublicZone> zones,
                                  List<PublicOffer> offers, FleetCapabilities fleet, List<PublicReview> reviews) {
}
