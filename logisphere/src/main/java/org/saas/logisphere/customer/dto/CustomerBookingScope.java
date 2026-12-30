package org.saas.logisphere.customer.dto;
import java.util.UUID;
/** Authenticated individual or active organization member; never supplied by the caller. */
public record CustomerBookingScope(UUID customerId, UUID organizationId) {}
