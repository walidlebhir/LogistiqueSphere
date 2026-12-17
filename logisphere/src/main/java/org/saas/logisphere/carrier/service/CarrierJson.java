package org.saas.logisphere.carrier.service;

import org.saas.logisphere.carrier.dto.OpeningSlot;
import org.saas.logisphere.shared.domain.DomainException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.DayOfWeek;
import java.util.List;
import java.util.Locale;

/** Conversion des colonnes JSONB du transporteur (horaires d'ouverture, codes postaux) depuis/vers des objets typés. */
final class CarrierJson {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private CarrierJson() {
    }

    static String openingHours(List<OpeningSlot> slots) {
        if (slots == null || slots.isEmpty()) {
            return null;
        }
        List<OpeningSlot> normalized = slots.stream().map(CarrierJson::validate).toList();
        return JSON.writeValueAsString(normalized);
    }

    static List<OpeningSlot> openingHours(String json) {
        return json == null ? List.of() : JSON.readValue(json, new TypeReference<List<OpeningSlot>>() { });
    }

    static String postalCodes(List<String> codes) {
        return codes == null || codes.isEmpty() ? null : JSON.writeValueAsString(codes);
    }

    static List<String> postalCodes(String json) {
        return json == null ? List.of() : JSON.readValue(json, new TypeReference<List<String>>() { });
    }

    private static OpeningSlot validate(OpeningSlot slot) {
        if (slot == null || slot.day() == null || slot.opens() == null || slot.closes() == null) {
            throw new DomainException("Créneau d'ouverture incomplet");
        }
        DayOfWeek day;
        try {
            day = DayOfWeek.valueOf(slot.day().strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new DomainException("Jour inconnu : " + slot.day());
        }
        if (!slot.opens().isBefore(slot.closes())) {
            throw new DomainException("L'heure d'ouverture doit précéder l'heure de fermeture (" + day + ")");
        }
        return new OpeningSlot(day.name(), slot.opens(), slot.closes());
    }
}
