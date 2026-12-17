package org.saas.logisphere.driver.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.saas.logisphere.fleet.dto.VehicleType;
import org.saas.logisphere.shared.domain.DomainException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** RG-FLT-02 : compatibilité permis / véhicule. */
class LicenseRulesTest {

    @ParameterizedTest(name = "permis {0} → {1} : {2}")
    @CsvSource({
            "A,     MOTORBIKE,    true",
            "B,     MOTORBIKE,    false",
            "B,     VAN,          true",
            "B,     TRUCK,        false",
            "C,     TRUCK,        true",
            "C,     VAN,          true",
            "C,     SEMI_TRAILER, false",
            "CE,    SEMI_TRAILER, true",
            "CE,    TRUCK,        true",
            "CE,    VAN,          true",
            "'A,B', MOTORBIKE,    true",
            "D,     VAN,          true"
    })
    @DisplayName("RG-FLT-02 : catégorie de permis exigée par type de véhicule")
    void compatibility(String categories, VehicleType type, boolean expected) {
        assertThat(LicenseRules.canDrive(LicenseRules.parse(categories), type)).isEqualTo(expected);
    }

    @Test
    void noLicenseDrivesNothing() {
        assertThat(LicenseRules.canDrive(LicenseRules.parse(null), VehicleType.VAN)).isFalse();
    }

    @Test
    void inputIsNormalizedAndFormattedInStableOrder() {
        var categories = LicenseRules.normalize(List.of(" c", "b", "B"));
        assertThat(LicenseRules.format(categories)).isEqualTo("B,C");
    }

    @Test
    void unknownCategoryIsRejected() {
        assertThatThrownBy(() -> LicenseRules.normalize(List.of("Z")))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode()).isEqualTo("INVALID_LICENSE_CATEGORY");
    }
}
