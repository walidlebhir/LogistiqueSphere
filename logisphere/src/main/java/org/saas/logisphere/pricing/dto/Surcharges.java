package org.saas.logisphere.pricing.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;

import java.math.BigDecimal;

/**
 * Suppléments d'une grille tarifaire (spec 05 US-COM-04 CA1), stockés en JSONB. Chaque champ est facultatif.
 *
 * @param fuelPercent      surcharge carburant, en % du prix de base
 * @param remoteAreaAmount supplément de zone (zone éloignée), montant fixe par expédition de cette grille
 * @param fragileAmount    montant fixe si le colis est fragile
 * @param saturdayAmount   montant fixe si la collecte a lieu un samedi
 * @param insurancePercent option assurance : % de la valeur déclarée, si le client la demande
 */
public record Surcharges(@DecimalMin("0") @DecimalMax("100") BigDecimal fuelPercent,
                         @DecimalMin("0") BigDecimal remoteAreaAmount,
                         @DecimalMin("0") BigDecimal fragileAmount,
                         @DecimalMin("0") BigDecimal saturdayAmount,
                         @DecimalMin("0") @DecimalMax("100") BigDecimal insurancePercent) {

    public static Surcharges none() {
        return new Surcharges(null, null, null, null, null);
    }
}
