package org.saas.logisphere.customer.service;

import org.saas.logisphere.shared.domain.DomainException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Lecteur CSV minimal (RFC 4180) pour les imports B2B, en Java pur :
 * <ul>
 *   <li>séparateur détecté sur la ligne d'en-têtes : « ; » (Excel en français) ou « , » ;</li>
 *   <li>champs entre guillemets, guillemets doublés, retours à la ligne dans un champ ;</li>
 *   <li>BOM UTF-8 ignoré, lignes vides ignorées, en-têtes insensibles à la casse et aux espaces.</li>
 * </ul>
 * Le nombre de lignes de données est borné pour protéger le serveur.
 */
final class CsvReader {

    /** Ligne de données : numéro de ligne dans le fichier (en-têtes = 1) et valeurs par en-tête normalisé. */
    record Row(int line, Map<String, String> values) {

        String get(String header) {
            String value = values.get(header);
            return value == null || value.isBlank() ? null : value.strip();
        }
    }

    record Table(List<String> headers, List<Row> rows) {
    }

    private CsvReader() {
    }

    static Table parse(String content, int maxRows) {
        if (content == null || content.isBlank()) {
            throw new DomainException("CSV_EMPTY", "Le fichier est vide");
        }
        String text = content.startsWith("﻿") ? content.substring(1) : content;
        char separator = detectSeparator(text);
        List<List<String>> records = new ArrayList<>();
        List<Integer> startLines = new ArrayList<>();
        tokenize(text, separator, records, startLines);
        if (records.isEmpty()) {
            throw new DomainException("CSV_EMPTY", "Le fichier est vide");
        }
        List<String> headers = records.getFirst().stream().map(CsvReader::normalizeHeader).toList();
        if (headers.stream().allMatch(String::isEmpty)) {
            throw new DomainException("CSV_HEADERS_MISSING", "La première ligne doit contenir les en-têtes");
        }
        List<Row> rows = new ArrayList<>();
        for (int i = 1; i < records.size(); i++) {
            List<String> record = records.get(i);
            if (record.stream().allMatch(v -> v == null || v.isBlank())) {
                continue; // ligne vide
            }
            if (rows.size() >= maxRows) {
                throw new DomainException("CSV_TOO_MANY_ROWS",
                        "Le fichier dépasse " + maxRows + " lignes : découpez-le en plusieurs imports");
            }
            Map<String, String> values = new LinkedHashMap<>();
            for (int c = 0; c < headers.size(); c++) {
                values.put(headers.get(c), c < record.size() ? record.get(c) : null);
            }
            rows.add(new Row(startLines.get(i), values));
        }
        return new Table(headers, rows);
    }

    /** « Référence commande » → « reference_commande » ; accents retirés pour accepter les en-têtes saisis à la main. */
    static String normalizeHeader(String header) {
        if (header == null) {
            return "";
        }
        String h = java.text.Normalizer.normalize(header.strip(), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_");
        return h.replaceAll("^_+|_+$", "");
    }

    /** Échappe une valeur pour un CSV produit par le serveur (rapport d'erreurs, export). */
    static String escape(Object value, char separator) {
        if (value == null) {
            return "";
        }
        String s = value.toString();
        // Neutralise les formules lors de l'ouverture dans un tableur (injection CSV).
        if (!s.isEmpty() && "=+-@".indexOf(s.charAt(0)) >= 0 && !s.matches("-?\\d+([.,]\\d+)?")) {
            s = "'" + s;
        }
        if (s.indexOf(separator) >= 0 || s.indexOf('"') >= 0 || s.indexOf('\n') >= 0 || s.indexOf('\r') >= 0) {
            return '"' + s.replace("\"", "\"\"") + '"';
        }
        return s;
    }

    private static char detectSeparator(String text) {
        int end = text.indexOf('\n');
        String first = end < 0 ? text : text.substring(0, end);
        long semicolons = first.chars().filter(ch -> ch == ';').count();
        long commas = first.chars().filter(ch -> ch == ',').count();
        return semicolons >= commas && semicolons > 0 ? ';' : ',';
    }

    private static void tokenize(String text, char separator, List<List<String>> records, List<Integer> startLines) {
        List<String> current = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        int line = 1;
        int recordStart = 1;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (quoted) {
                if (ch == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    if (ch == '\n') {
                        line++;
                    }
                    field.append(ch);
                }
            } else if (ch == '"' && field.isEmpty()) {
                quoted = true;
            } else if (ch == separator) {
                current.add(field.toString());
                field.setLength(0);
            } else if (ch == '\r') {
                // ignoré : \r\n traité sur \n
            } else if (ch == '\n') {
                current.add(field.toString());
                field.setLength(0);
                records.add(current);
                startLines.add(recordStart);
                current = new ArrayList<>();
                line++;
                recordStart = line;
            } else {
                field.append(ch);
            }
        }
        if (quoted) {
            throw new DomainException("CSV_MALFORMED", "Guillemet non fermé à partir de la ligne " + recordStart);
        }
        if (!field.isEmpty() || !current.isEmpty()) {
            current.add(field.toString());
            records.add(current);
            startLines.add(recordStart);
        }
    }
}
