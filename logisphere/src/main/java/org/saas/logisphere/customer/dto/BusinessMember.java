package org.saas.logisphere.customer.dto;

import java.util.UUID;

/** Membre actif d'une organisation cliente, relu en base à chaque requête (RG-TR-13). */
public record BusinessMember(UUID customerId, UUID userId, UUID organizationId, boolean owner) {
}
