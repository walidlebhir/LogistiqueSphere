package org.saas.logisphere.customer.service;

import org.junit.jupiter.api.Test;
import org.saas.logisphere.shared.domain.DomainException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CsvReaderTest {

    @Test
    void detectsSemicolonQuotesBomAndLineNumbers() {
        String csv = "﻿Référence commande;Destinataire;Adresse\r\n"
                + "CMD-1;\"El Fassi; Amina\";\"12 bd\nZerktouni\"\r\n"
                + "\r\n"
                + "CMD-2;Karim;\"Rue \"\"A\"\"\"\r\n";
        CsvReader.Table table = CsvReader.parse(csv, 10);

        assertThat(table.headers()).containsExactly("reference_commande", "destinataire", "adresse");
        assertThat(table.rows()).hasSize(2);
        assertThat(table.rows().get(0).line()).isEqualTo(2);
        assertThat(table.rows().get(0).get("destinataire")).isEqualTo("El Fassi; Amina");
        assertThat(table.rows().get(0).get("adresse")).isEqualTo("12 bd\nZerktouni");
        assertThat(table.rows().get(1).line()).isEqualTo(5);
        assertThat(table.rows().get(1).get("adresse")).isEqualTo("Rue \"A\"");
    }

    @Test
    void commaSeparatorAndMissingTrailingColumns() {
        CsvReader.Table table = CsvReader.parse("a,b,c\n1,2\n", 10);
        assertThat(table.rows().getFirst().get("b")).isEqualTo("2");
        assertThat(table.rows().getFirst().get("c")).isNull();
    }

    @Test
    void rejectsEmptyMalformedOrTooLargeFiles() {
        assertThatThrownBy(() -> CsvReader.parse("  ", 10)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> CsvReader.parse("a;b\n\"oops;1\n", 10))
                .isInstanceOf(DomainException.class).hasMessageContaining("Guillemet");
        assertThatThrownBy(() -> CsvReader.parse("a\n1\n2\n3\n", 2))
                .isInstanceOf(DomainException.class).hasMessageContaining("2 lignes");
    }

    @Test
    void escapeQuotesSeparatorsAndNeutralizesFormulas() {
        assertThat(CsvReader.escape("a;b", ';')).isEqualTo("\"a;b\"");
        assertThat(CsvReader.escape("=SUM(A1)", ';')).isEqualTo("'=SUM(A1)");
        assertThat(CsvReader.escape("-12.5", ';')).isEqualTo("-12.5");
        assertThat(CsvReader.escape(null, ';')).isEmpty();
    }
}
