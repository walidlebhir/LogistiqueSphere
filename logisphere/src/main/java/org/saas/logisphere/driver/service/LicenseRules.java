package org.saas.logisphere.driver.service;

import org.saas.logisphere.fleet.dto.VehicleType;
import org.saas.logisphere.shared.domain.DomainException;

import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Règles de permis de conduire, en Java pur (testables sans Spring).
 * <p>
 * RG-FLT-02 — compatibilité permis / véhicule : moto → A ; utilitaire ≤ 3,5 t → B ; camion → C ; semi-remorque → CE.
 * Un permis supérieur couvre les catégories inférieures du poids lourd : CE ⇒ C ⇒ B (un permis C exige le B).
 */
public final class LicenseRules {

    /** Catégories acceptées (ordre d'affichage). */
    public enum Category { A, B, C, CE, D }

    private LicenseRules() {
    }

    /** Catégorie exigée pour conduire un type de véhicule. */
    public static Category requiredFor(VehicleType type) {
        return switch (type) {
            case MOTORBIKE -> Category.A;
            case VAN -> Category.B;
            case TRUCK -> Category.C;
            case SEMI_TRAILER -> Category.CE;
        };
    }

    /** Vrai si l'ensemble des catégories détenues permet de conduire ce type de véhicule. */
    public static boolean canDrive(Collection<Category> held, VehicleType type) {
        Set<Category> effective = EnumSet.noneOf(Category.class);
        effective.addAll(held);
        if (effective.contains(Category.CE)) {
            effective.add(Category.C);
        }
        if (effective.contains(Category.C) || effective.contains(Category.D)) {
            effective.add(Category.B);
        }
        return effective.contains(requiredFor(type));
    }

    /** Analyse « B,C » (colonne license_category) ; chaîne vide ou nulle → aucune catégorie. */
    public static Set<Category> parse(String stored) {
        if (stored == null || stored.isBlank()) {
            return EnumSet.noneOf(Category.class);
        }
        return normalize(Arrays.asList(stored.split(",")));
    }

    /** Normalise une liste saisie (majuscules, sans doublon) ; catégorie inconnue → 422. */
    public static Set<Category> normalize(List<String> values) {
        Set<Category> result = new LinkedHashSet<>();
        if (values == null) {
            return result;
        }
        for (String value : values) {
            String v = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
            if (v.isEmpty()) {
                continue;
            }
            try {
                result.add(Category.valueOf(v));
            } catch (IllegalArgumentException e) {
                throw new DomainException("INVALID_LICENSE_CATEGORY", "Catégorie de permis inconnue : " + value);
            }
        }
        return result;
    }

    /** Format de stockage (« B,C »), ou {@code null} si aucune catégorie. */
    public static String format(Collection<Category> categories) {
        if (categories == null || categories.isEmpty()) {
            return null;
        }
        return categories.stream().sorted().map(Enum::name).collect(Collectors.joining(","));
    }
}
