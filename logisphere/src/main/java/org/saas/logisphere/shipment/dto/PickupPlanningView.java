package org.saas.logisphere.shipment.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Résumé opérationnel minimal, sans prix, contacts ni jeton de suivi invité. */
public record PickupPlanningView(UUID shipmentId, UUID parcelId, String trackingNumber, String barcode,
                                 @Schema(allowableValues = {"CREATED", "READY_FOR_PICKUP"}) String status,
                                 UUID agencyId, UUID offerId, String offerName,
                                 @Schema(allowableValues = {"STANDARD", "EXPRESS"}) String serviceType,
                                 String originCity, String destinationCity, UUID originAddressId,
                                 UUID destinationAddressId, BigDecimal weightKg, Instant pickupSlotStart,
                                 Instant pickupSlotEnd, Instant createdAt, Long version) {}
