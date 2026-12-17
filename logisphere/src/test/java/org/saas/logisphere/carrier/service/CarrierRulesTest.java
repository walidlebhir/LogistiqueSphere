package org.saas.logisphere.carrier.service;

import org.junit.jupiter.api.Test;
import org.saas.logisphere.carrier.dto.OpeningSlot;
import org.saas.logisphere.carrier.infrastructure.entity.Carrier;
import org.saas.logisphere.carrier.infrastructure.entity.MarketplaceStatus;
import org.saas.logisphere.shared.domain.DomainException;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CarrierRulesTest {

    private final CarrierValidator rules = new CarrierValidator();

    @Test
    void siteCodesAreNormalized() {
        assertThat(rules.normalizeSiteCode(" cas-01 ")).isEqualTo("CAS-01");
        assertThatThrownBy(() -> rules.normalizeSiteCode("x")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> rules.normalizeSiteCode("code avec espace")).isInstanceOf(DomainException.class);
    }

    @Test
    void zoneNeedsATarget() {
        assertThat(rules.normalizePostalCodes(List.of("20000", " 20000", "20250"))).containsExactly("20000", "20250");
        assertThatThrownBy(() -> rules.requireZoneTarget(null, " ", List.of())).isInstanceOf(DomainException.class);
        rules.requireZoneTarget(null, "Casablanca", List.of());
    }

    @Test
    void publicationRequiresACompleteProfile() {
        Carrier carrier = Carrier.create(UUID.randomUUID(), "Atlas SARL", "Atlas");
        assertThat(rules.missingForPublication(carrier, 0, 0)).hasSize(4);

        carrier.updateProfile("Atlas", "Messagerie express", null, "contact@atlas.ma", null, null, null);
        assertThat(rules.missingForPublication(carrier, 1, 1)).isEmpty();

        carrier.submitForValidation();
        assertThat(carrier.getMarketplaceStatus()).isEqualTo(MarketplaceStatus.PENDING_VALIDATION);
    }

    @Test
    void openingHoursRoundTripThroughJson() {
        String json = CarrierJson.openingHours(List.of(
                new OpeningSlot("monday", LocalTime.of(8, 0), LocalTime.of(18, 0))));
        assertThat(json).contains("MONDAY");
        assertThat(CarrierJson.openingHours(json))
                .containsExactly(new OpeningSlot("MONDAY", LocalTime.of(8, 0), LocalTime.of(18, 0)));

        assertThatThrownBy(() -> CarrierJson.openingHours(List.of(
                new OpeningSlot("MONDAY", LocalTime.of(18, 0), LocalTime.of(8, 0)))))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> CarrierJson.openingHours(List.of(
                new OpeningSlot("LUNDI", LocalTime.of(8, 0), LocalTime.of(18, 0)))))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void postalCodesRoundTripThroughJson() {
        String json = CarrierJson.postalCodes(List.of("20000", "20250"));
        assertThat(CarrierJson.postalCodes(json)).containsExactly("20000", "20250");
        assertThat(CarrierJson.postalCodes(List.of())).isNull();
    }
}
