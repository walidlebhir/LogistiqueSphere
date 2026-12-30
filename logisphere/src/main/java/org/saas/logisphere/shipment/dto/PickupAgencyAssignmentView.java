package org.saas.logisphere.shipment.dto;

import java.util.UUID;

/** Résultat minimal d'un rattachement manuel, avec la nouvelle version de l'expédition. */
public record PickupAgencyAssignmentView(UUID shipmentId, UUID agencyId, Long version) {}
