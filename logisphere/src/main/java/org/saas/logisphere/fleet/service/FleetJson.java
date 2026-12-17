package org.saas.logisphere.fleet.service;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Locale;

/** Conversion de la colonne JSONB {@code equipment} depuis/vers une liste de codes normalisés (majuscules). */
final class FleetJson {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private FleetJson() {
    }

    static String codes(List<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return null;
        }
        List<String> normalized = codes.stream()
                .map(c -> c.trim().toUpperCase(Locale.ROOT).replace(' ', '_'))
                .distinct().sorted().toList();
        return JSON.writeValueAsString(normalized);
    }

    static List<String> codes(String json) {
        return json == null ? List.of() : JSON.readValue(json, new TypeReference<List<String>>() { });
    }


}
