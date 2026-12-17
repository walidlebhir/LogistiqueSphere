package org.saas.logisphere.customer.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.shared.domain.DomainException;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Règles pures du client professionnel : téléphone, déduplication, nombres saisis dans un tableur. */
class B2bRulesTest {

    private final B2bRules rules = new B2bRules();

    @Test
    void moroccanPhoneFormatsAreEquivalent() {
        assertThat(rules.normalizePhone("+212 661-23-45-67")).isEqualTo("0661234567");
        assertThat(rules.normalizePhone("00212661234567")).isEqualTo("0661234567");
        assertThat(rules.normalizePhone("0661 23 45 67")).isEqualTo("0661234567");
        assertThat(rules.isValidPhone("abc")).isFalse();
        assertThat(rules.isValidPhone("+33 6 12 34 56 78")).isTrue();
    }

    @Test
    @DisplayName("US-B2B-03 CA2 : déduplication sur (nom, téléphone, adresse normalisée)")
    void dedupKeyIgnoresCaseAccentsPunctuationAndPhoneFormat() {
        String a = rules.recipientDedupKey("Amina El Fassi", "+212 661 23 45 67", "12, Bd Zerktouni", "Casablanca",
                "20000", "MA");
        String b = rules.recipientDedupKey("amina el fassi", "0661234567", "12 bd zerktouni", "CASABLANCA", "20000",
                "ma");
        String other = rules.recipientDedupKey("Amina El Fassi", "0661234567", "14 bd Zerktouni", "Casablanca",
                "20000", "MA");
        assertThat(a).isEqualTo(b).hasSize(64);
        assertThat(other).isNotEqualTo(a);
        assertThat(rules.normalizeText("Fès  Médina")).isEqualTo("fes medina");
    }

    @Test
    void decimalsAcceptCommaOrDot() {
        assertThat(rules.parseDecimal("2,5")).isEqualByComparingTo(new BigDecimal("2.5"));
        assertThat(rules.parseDecimal(" 1 250.75 ")).isEqualByComparingTo(new BigDecimal("1250.75"));
        assertThat(rules.parseDecimal("")).isNull();
        assertThat(rules.parseDecimal(null)).isNull();
        assertThatThrownBy(() -> rules.parseDecimal("12kg")).isInstanceOf(DomainException.class);
    }
}
