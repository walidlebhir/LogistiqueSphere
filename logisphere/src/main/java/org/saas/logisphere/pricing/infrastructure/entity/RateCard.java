package org.saas.logisphere.pricing.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.IsoCodes;
import org.saas.logisphere.shared.domain.Money;
import org.saas.logisphere.shared.domain.TenantOwned;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Ligne de grille tarifaire d'une offre, pour une tranche de poids et un couple de zones,
 * avec dates d'effet. Une modification de tarif crée une nouvelle ligne (les devis gardent la leur).
 */
@Entity
@Table(name = "rate_card", schema = "pricing")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RateCard extends AuditableEntity implements TenantOwned {

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "service_offer_id", nullable = false, updatable = false)
    private UUID serviceOfferId;

    @Column(name = "origin_zone_id", updatable = false)
    private UUID originZoneId;

    @Column(name = "destination_zone_id", updatable = false)
    private UUID destinationZoneId;

    @Column(name = "weight_from_kg", nullable = false, precision = 10, scale = 3, updatable = false)
    private BigDecimal weightFromKg;

    @Column(name = "weight_to_kg", precision = 10, scale = 3, updatable = false)
    private BigDecimal weightToKg;

    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(name = "base_price", nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal basePrice;

    @Column(name = "price_per_kg", nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal pricePerKg;

    @Column(name = "minimum_price", precision = 14, scale = 2, updatable = false)
    private BigDecimal minimumPrice;

    /** Diviseur volumétrique en cm³/kg (ex. 5000) ; nul si le poids volumétrique ne s'applique pas. */
    @Column(name = "volumetric_divisor", updatable = false)
    private Integer volumetricDivisor;

    /** Suppléments (carburant, zone éloignée, fragile...) au format JSON. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "surcharges", columnDefinition = "jsonb", updatable = false)
    private String surcharges;

    @Column(name = "valid_from", nullable = false, updatable = false)
    private LocalDate validFrom;

    @Column(name = "valid_to")
    private LocalDate validTo;

    private RateCard(UUID tenantId, UUID serviceOfferId, UUID originZoneId, UUID destinationZoneId,
                     BigDecimal weightFromKg, BigDecimal weightToKg, Money basePrice, Money pricePerKg,
                     Money minimumPrice, Integer volumetricDivisor, String surchargesJson,
                     LocalDate validFrom, LocalDate validTo) {
        super(Ids.newId());
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
        this.serviceOfferId = Objects.requireNonNull(serviceOfferId, "serviceOfferId");
        this.originZoneId = originZoneId;
        this.destinationZoneId = destinationZoneId;
        this.weightFromKg = Objects.requireNonNull(weightFromKg, "weightFromKg");
        this.weightToKg = weightToKg;
        if (weightToKg != null && weightToKg.compareTo(weightFromKg) <= 0) {
            throw new DomainException("Tranche de poids invalide");
        }
        this.currency = IsoCodes.requireCurrency(basePrice.currency());
        if (!currency.equals(pricePerKg.currency()) || (minimumPrice != null && !currency.equals(minimumPrice.currency()))) {
            throw new DomainException("Une grille tarifaire utilise une seule devise");
        }
        this.basePrice = basePrice.amount();
        this.pricePerKg = pricePerKg.amount();
        this.minimumPrice = minimumPrice == null ? null : minimumPrice.amount();
        if (volumetricDivisor != null && volumetricDivisor <= 0) {
            throw new DomainException("Diviseur volumétrique invalide");
        }
        this.volumetricDivisor = volumetricDivisor;
        this.surcharges = surchargesJson;
        this.validFrom = Objects.requireNonNull(validFrom, "validFrom");
        this.validTo = validTo;
        if (validTo != null && validTo.isBefore(validFrom)) {
            throw new DomainException("Dates d'effet invalides");
        }
    }

    public static RateCard define(UUID tenantId, UUID serviceOfferId, UUID originZoneId, UUID destinationZoneId,
                                  BigDecimal weightFromKg, BigDecimal weightToKg, Money basePrice, Money pricePerKg,
                                  Money minimumPrice, Integer volumetricDivisor, String surchargesJson,
                                  LocalDate validFrom, LocalDate validTo) {
        return new RateCard(tenantId, serviceOfferId, originZoneId, destinationZoneId, weightFromKg, weightToKg,
                basePrice, pricePerKg, minimumPrice, volumetricDivisor, surchargesJson, validFrom, validTo);
    }

    /** Clôture la grille : elle ne s'applique plus après cette date. */
    public void expireAfter(LocalDate lastDay) {
        if (lastDay.isBefore(validFrom)) {
            throw new DomainException("Date de fin antérieure au début de validité");
        }
        this.validTo = lastDay;
    }

    /** Vrai si la grille ne s'applique plus après {@code day} (fin de validité passée). */
    public boolean isExpiredOn(LocalDate day) {
        return validTo != null && validTo.isBefore(day);
    }

    /** Tranche de poids [de, à[ commune avec une autre grille (fin nulle = sans limite). */
    public boolean overlapsWeight(BigDecimal from, BigDecimal to) {
        boolean startsBeforeOtherEnds = to == null || weightFromKg.compareTo(to) < 0;
        boolean otherStartsBeforeEnd = weightToKg == null || from.compareTo(weightToKg) < 0;
        return startsBeforeOtherEnds && otherStartsBeforeEnd;
    }

    /** Période [début, fin] commune avec une autre période (fin nulle = sans limite). */
    public boolean overlapsPeriod(LocalDate from, LocalDate to) {
        boolean startsBeforeOtherEnds = to == null || !validFrom.isAfter(to);
        boolean otherStartsBeforeEnd = validTo == null || !from.isAfter(validTo);
        return startsBeforeOtherEnds && otherStartsBeforeEnd;
    }

    /** Même offre et même couple de zones (zone nulle = toutes). */
    public boolean sameRoute(UUID origin, UUID destination) {
        return Objects.equals(originZoneId, origin) && Objects.equals(destinationZoneId, destination);
    }

    /** Même tranche de poids exactement (remplacement planifié d'un tarif, US-COM-06). */
    public boolean sameWeightBand(BigDecimal from, BigDecimal to) {
        return weightFromKg.compareTo(from) == 0
                && (weightToKg == null ? to == null : to != null && weightToKg.compareTo(to) == 0);
    }

    public boolean isValidOn(LocalDate day) {
        return !day.isBefore(validFrom) && (validTo == null || !day.isAfter(validTo));
    }

    public boolean coversWeight(BigDecimal chargeableWeightKg) {
        return chargeableWeightKg.compareTo(weightFromKg) >= 0
                && (weightToKg == null || chargeableWeightKg.compareTo(weightToKg) < 0);
    }

    /** Poids volumétrique en kg (L x l x h en cm / diviseur), arrondi au gramme supérieur. */
    public BigDecimal volumetricWeightKg(BigDecimal lengthCm, BigDecimal widthCm, BigDecimal heightCm) {
        if (volumetricDivisor == null || lengthCm == null || widthCm == null || heightCm == null) {
            return BigDecimal.ZERO.setScale(3);
        }
        return lengthCm.multiply(widthCm).multiply(heightCm)
                .divide(BigDecimal.valueOf(volumetricDivisor), 3, RoundingMode.CEILING);
    }

    /** Poids taxable : le maximum entre poids réel et poids volumétrique. */
    public BigDecimal chargeableWeightKg(BigDecimal realWeightKg, BigDecimal volumetricWeightKg) {
        return realWeightKg.max(volumetricWeightKg).setScale(3, RoundingMode.CEILING);
    }

    /** Prix de transport hors suppléments, options et taxes : base + prix/kg x poids, avec minimum. */
    public Money transportPrice(BigDecimal chargeableWeightKg) {
        BigDecimal price = basePrice.add(pricePerKg.multiply(chargeableWeightKg)).setScale(Money.SCALE, RoundingMode.HALF_EVEN);
        if (minimumPrice != null && price.compareTo(minimumPrice) < 0) {
            price = minimumPrice;
        }
        return new Money(price, currency);
    }
}
