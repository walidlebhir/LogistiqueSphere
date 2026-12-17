package org.saas.logisphere.pricing.service;

import org.saas.logisphere.pricing.dto.Surcharges;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

/** Lecture / écriture JSON des suppléments et des snapshots de devis (colonnes JSONB). */
final class PricingJson {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private PricingJson() {
    }

    static String write(Surcharges surcharges) {
        return surcharges == null ? null : JSON.writeValueAsString(surcharges);
    }

    static Surcharges surcharges(String json) {
        return json == null || json.isBlank() ? null : JSON.readValue(json, Surcharges.class);
    }

    static String write(Map<String, Object> snapshot) {
        return JSON.writeValueAsString(snapshot);
    }
}
