package org.saas.logisphere.shipment.dto;

import java.util.UUID;

/** Identité immuable du colis à imprimer, sans adresse, jeton invité ni donnée personnelle. */
public record ParcelLabel(UUID shipmentId, String trackingNumber, String barcode) {}
