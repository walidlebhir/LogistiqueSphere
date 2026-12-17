package org.saas.logisphere.booking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Réserver une ou plusieurs demandes d'expédition READY chez l'offre choisie (spec 03 US-B2B-04 CA3/CA4, bouton
 * « Choisir » de la marketplace). Une réservation est créée par demande (une adresse de destination chacune).
 *
 * @param pickupMode  HOME_PICKUP, AGENCY_DROPOFF ou RELAY_DROPOFF (selon les options de l'offre)
 * @param paymentMode ON_ACCOUNT (défaut, compte professionnel) ou ONLINE (paiement en ligne, étape suivante)
 * @param insured     option assurance ad valorem sur la valeur déclarée
 */
public record BookShipmentRequests(@NotEmpty @Size(max = 100) List<@NotNull UUID> requestIds,
                                   @NotNull UUID offerId,
                                   @NotBlank String pickupMode,
                                   Instant pickupSlotStart,
                                   Instant pickupSlotEnd,
                                   @Size(max = 500) String instructions,
                                   String paymentMode,
                                   boolean insured) {
}
