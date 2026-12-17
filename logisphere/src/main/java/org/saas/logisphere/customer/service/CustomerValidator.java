package org.saas.logisphere.customer.service;

import org.saas.logisphere.shared.domain.DomainException;

import java.util.regex.Pattern;

/**
 * Règles du domaine client indépendantes de la persistance. Java pur.
 */
public final class CustomerValidator {

    /** ICE marocain (15 chiffres) ou numéro de TVA/identifiant fiscal étranger (5 à 50 caractères alphanumériques). */
    private static final Pattern MOROCCAN_ICE = Pattern.compile("\\d{15}");
    private static final Pattern FOREIGN_TAX_ID = Pattern.compile("[A-Z0-9][A-Z0-9 .\\-/]{3,48}[A-Z0-9]");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    /** Normalise et valide l'identifiant fiscal d'une organisation cliente (obligatoire pour un compte entreprise). */
    public String normalizeTaxId(String taxId, String countryCode) {
        if (taxId == null || taxId.isBlank()) {
            throw new DomainException("L'identifiant fiscal (ICE / TVA) est obligatoire pour un compte entreprise");
        }
        String value = taxId.strip().toUpperCase();
        boolean valid = "MA".equals(countryCode) ? MOROCCAN_ICE.matcher(value).matches()
                : FOREIGN_TAX_ID.matcher(value).matches();
        if (!valid) {
            throw new DomainException("MA".equals(countryCode)
                    ? "L'ICE doit contenir 15 chiffres" : "Identifiant fiscal invalide");
        }
        return value;
    }

    public String requireLegalName(String legalName) {
        if (legalName == null || legalName.isBlank() || legalName.strip().length() > 200) {
            throw new DomainException("Raison sociale invalide");
        }
        return legalName.strip();
    }

    /** Email de facturation facultatif ; s'il est fourni, il doit être valide. */
    public String normalizeBillingEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        String value = email.strip().toLowerCase();
        if (!EMAIL.matcher(value).matches()) {
            throw new DomainException("Email de facturation invalide");
        }
        return value;
    }
}
