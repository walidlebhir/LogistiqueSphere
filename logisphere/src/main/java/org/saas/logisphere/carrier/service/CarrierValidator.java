package org.saas.logisphere.carrier.service;

import org.saas.logisphere.carrier.infrastructure.entity.Carrier;
import org.saas.logisphere.shared.domain.DomainException;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Règles du domaine transporteur indépendantes de la persistance. Java pur.
 */
public final class CarrierValidator {

    private static final Pattern SITE_CODE = Pattern.compile("[A-Z0-9][A-Z0-9_-]{1,29}");
    private static final Pattern POSTAL_CODE = Pattern.compile("[A-Z0-9][A-Z0-9 -]{1,9}");

    /** Code d'agence ou de hub : majuscules, chiffres, tiret ou souligné (2 à 30 caractères). */
    public String normalizeSiteCode(String code) {
        String value = code == null ? "" : code.strip().toUpperCase();
        if (!SITE_CODE.matcher(value).matches()) {
            throw new DomainException("Code invalide (2 à 30 caractères : A-Z, 0-9, - ou _)");
        }
        return value;
    }

    public List<String> normalizePostalCodes(List<String> codes) {
        if (codes == null) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (String code : codes) {
            String value = code == null ? "" : code.strip().toUpperCase();
            if (!POSTAL_CODE.matcher(value).matches()) {
                throw new DomainException("Code postal invalide : " + code);
            }
            if (!result.contains(value)) {
                result.add(value);
            }
        }
        return result;
    }

    /**
     * Une zone doit cibler au moins une ville, une région ou des codes postaux
     * (sinon elle couvrirait tout le pays, ce qui doit être explicite via la région).
     */
    public void requireZoneTarget(String region, String city, List<String> postalCodes) {
        if (isBlank(region) && isBlank(city) && postalCodes.isEmpty()) {
            throw new DomainException("Une zone doit préciser une région, une ville ou des codes postaux");
        }
    }

    /**
     * Liste des éléments manquants avant de pouvoir demander la publication sur la marketplace.
     * Vide = profil complet.
     */
    public List<String> missingForPublication(Carrier carrier, long activeCoverageZones, long activeSites) {
        List<String> missing = new ArrayList<>();
        if (isBlank(carrier.getDescription())) {
            missing.add("description");
        }
        if (isBlank(carrier.getPublicEmail()) && isBlank(carrier.getPublicPhone())) {
            missing.add("contact public (email ou téléphone)");
        }
        if (activeCoverageZones == 0) {
            missing.add("au moins une zone de couverture");
        }
        if (activeSites == 0) {
            missing.add("au moins une agence ou un hub");
        }
        return missing;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
