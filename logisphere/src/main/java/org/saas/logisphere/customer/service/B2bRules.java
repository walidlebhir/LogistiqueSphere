package org.saas.logisphere.customer.service;

import org.saas.logisphere.shared.domain.DomainException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Règles du domaine client professionnel indépendantes de la persistance (Java pur, testées unitairement).
 */
public final class B2bRules {

    private static final Pattern PHONE = Pattern.compile("[+0-9 ().\\-]{6,30}");
    private static final Pattern DECIMAL = Pattern.compile("-?\\d{1,12}([.,]\\d{1,3})?");

    /**
     * Normalise un téléphone pour la comparaison : chiffres seuls, indicatif marocain unifié
     * ({@code 0661…} ≡ {@code +212661…} ≡ {@code 00212661…}).
     */
    public String normalizePhone(String phone) {
        if (phone == null) {
            return "";
        }
        String digits = phone.replaceAll("\\D", "");
        if (digits.startsWith("00")) {
            digits = digits.substring(2);
        }
        if (digits.startsWith("212") && digits.length() == 12) {
            digits = "0" + digits.substring(3);
        }
        return digits;
    }

    public boolean isValidPhone(String phone) {
        return phone != null && PHONE.matcher(phone.strip()).matches() && normalizePhone(phone).length() >= 6;
    }

    /**
     * Texte normalisé : minuscules, sans accents, ponctuation réduite à des espaces simples.
     * « 12, Bd  Zerktouni » et « 12 bd zerktouni » donnent la même valeur.
     */
    public String normalizeText(String value) {
        if (value == null) {
            return "";
        }
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ")
                .strip();
    }

    /**
     * Clé de déduplication d'un destinataire (US-B2B-03 CA2) : SHA-256 de (nom, téléphone, adresse normalisée).
     * L'adresse normalisée regroupe ligne 1, ville, code postal et pays.
     */
    public String recipientDedupKey(String name, String phone, String line1, String city, String postalCode,
                                    String countryCode) {
        String canonical = String.join("|", normalizeText(name), normalizePhone(phone), normalizeText(line1),
                normalizeText(city), normalizeText(postalCode), normalizeText(countryCode));
        return sha256(canonical);
    }

    /**
     * Lit un nombre décimal saisi dans un tableur : « 12,5 » ou « 12.5 » ; nul si vide.
     *
     * @throws DomainException si la valeur n'est pas un nombre
     */
    public BigDecimal parseDecimal(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.strip().replace(" ", "").replace(" ", "");
        if (!DECIMAL.matcher(value).matches()) {
            throw new DomainException("INVALID_NUMBER", "Nombre invalide : " + raw.strip());
        }
        return new BigDecimal(value.replace(',', '.'));
    }

    static String sha256(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }
}
