package org.saas.logisphere.booking.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.customer.dto.BookableRequest;
import org.saas.logisphere.marketplace.dto.OfferTerms;
import org.saas.logisphere.shared.domain.DomainException;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Règles de réservation hors prix : transporteur imposé, COD autorisé et plafonné (RG-B2B-03). */
class BookingCompatibilityTest {

    private static final UUID CARRIER_TENANT = UUID.randomUUID();

    private static OfferTerms offer(boolean cod, String codMax) {
        return new OfferTerms(UUID.randomUUID(), CARRIER_TENANT, UUID.randomUUID(), "Atlas", "Standard", "STANDARD",
                "ROAD", "NATIONAL", null, null, true, false, cod, codMax == null ? null : new BigDecimal(codMax),
                "MAD", 1, 3, false, 24, true);
    }

    private static BookableRequest request(String cod, String strategy, UUID imposedTenant) {
        return new BookableRequest(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "CMD-1", "Sara",
                "+212600000000", "12 rue Atlas", "Rabat", null, "MA", new BigDecimal("2"), null, null, null,
                "Livres", null, cod == null ? null : new BigDecimal(cod), "MAD", strategy, imposedTenant,
                new BookableRequest.SenderAddress(UUID.randomUUID(), "Casablanca", null, null, "MA"));
    }

    @Test
    @DisplayName("Transporteur imposé : seule une offre de ce transporteur convient")
    void imposedCarrier() {
        assertThat(BookingService.incompatibility(request(null, "FIXED_CARRIER", UUID.randomUUID()),
                offer(false, null))).isEqualTo("CARRIER_IMPOSED");
        assertThat(BookingService.incompatibility(request(null, "FIXED_CARRIER", CARRIER_TENANT),
                offer(false, null))).isNull();
        assertThat(BookingService.incompatibility(request(null, "CHEAPEST", null), offer(false, null))).isNull();
    }

    @Test
    @DisplayName("COD : refusé si l'offre ne le propose pas ou au-delà du plafond")
    void cashOnDelivery() {
        assertThat(BookingService.incompatibility(request("300", "CHEAPEST", null), offer(false, null)))
                .isEqualTo("COD_NOT_ALLOWED");
        assertThat(BookingService.incompatibility(request("3000", "CHEAPEST", null), offer(true, "2000")))
                .isEqualTo("COD_LIMIT_EXCEEDED");
        assertThat(BookingService.incompatibility(request("2000", "CHEAPEST", null), offer(true, "2000"))).isNull();
        assertThatThrownBy(() -> BookingService.checkCompatibility(request("300", "CHEAPEST", null),
                offer(false, null))).isInstanceOf(DomainException.class).hasMessageContaining("CMD-1");
    }
}
