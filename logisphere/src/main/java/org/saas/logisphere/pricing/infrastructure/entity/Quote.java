package org.saas.logisphere.pricing.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.LifecycleStatus;
import org.saas.logisphere.shared.domain.Money;
import org.saas.logisphere.shared.domain.TenantOwned;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Devis versionné à durée de validité. Les montants sont figés à l'émission ; seul le statut évolue.
 * L'acceptation vérifie le propriétaire et l'expiration ; la réservation en copie un snapshot.
 * Pour l'international, les droits et taxes estimés restent séparés du prix garanti.
 */
@Entity
@Table(name = "quote", schema = "pricing")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Quote extends AuditableEntity implements TenantOwned {

    @Column(name = "customer_id", updatable = false)
    private UUID customerId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "service_offer_id", nullable = false, updatable = false)
    private UUID serviceOfferId;

    @Column(name = "rate_card_id", updatable = false)
    private UUID rateCardId;

    @Column(name = "origin_address_id", updatable = false)
    private UUID originAddressId;

    @Column(name = "destination_address_id", updatable = false)
    private UUID destinationAddressId;

    @Column(name = "quote_version", nullable = false, updatable = false)
    private int quoteVersion;

    @Column(name = "real_weight_kg", precision = 10, scale = 3, updatable = false)
    private BigDecimal realWeightKg;

    @Column(name = "volumetric_weight_kg", precision = 10, scale = 3, updatable = false)
    private BigDecimal volumetricWeightKg;

    @Column(name = "chargeable_weight_kg", precision = 10, scale = 3, updatable = false)
    private BigDecimal chargeableWeightKg;

    @Column(name = "base_amount", nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal baseAmount;

    @Column(name = "surcharges_amount", nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal surchargesAmount;

    @Column(name = "options_amount", nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal optionsAmount;

    @Column(name = "tax_amount", nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal taxAmount;

    @Column(name = "discount_amount", nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal discountAmount;

    @Column(name = "total_amount", nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal totalAmount;

    @Column(name = "estimated_duties", precision = 14, scale = 2, updatable = false)
    private BigDecimal estimatedDuties;

    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(name = "exchange_rate", precision = 18, scale = 8, updatable = false)
    private BigDecimal exchangeRate;

    @Column(name = "exchange_rate_date", updatable = false)
    private LocalDate exchangeRateDate;

    @Column(name = "valid_until", nullable = false, updatable = false)
    private Instant validUntil;

    @Column(name = "manual", nullable = false, updatable = false)
    private boolean manual;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "pricing_snapshot", columnDefinition = "jsonb", updatable = false)
    private String pricingSnapshot;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private QuoteStatus status;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    private Quote(Issue issue) {
        super(Ids.newId());
        this.customerId = issue.customerId();
        this.tenantId = Objects.requireNonNull(issue.tenantId(), "tenantId");
        this.serviceOfferId = Objects.requireNonNull(issue.serviceOfferId(), "serviceOfferId");
        this.rateCardId = issue.rateCardId();
        this.originAddressId = issue.originAddressId();
        this.destinationAddressId = issue.destinationAddressId();
        if (issue.quoteVersion() < 1) {
            throw new DomainException("Version de devis invalide");
        }
        this.quoteVersion = issue.quoteVersion();
        this.realWeightKg = issue.realWeightKg();
        this.volumetricWeightKg = issue.volumetricWeightKg();
        this.chargeableWeightKg = issue.chargeableWeightKg();
        QuoteAmounts amounts = Objects.requireNonNull(issue.amounts(), "amounts");
        this.currency = amounts.currency();
        this.baseAmount = amounts.base().amount();
        this.surchargesAmount = amounts.surcharges().amount();
        this.optionsAmount = amounts.options().amount();
        this.taxAmount = amounts.tax().amount();
        this.discountAmount = amounts.discount().amount();
        this.totalAmount = amounts.total().amount();
        if (issue.estimatedDuties() != null) {
            if (!currency.equals(issue.estimatedDuties().currency())) {
                throw new DomainException("Droits estimés dans une autre devise que le devis");
            }
            this.estimatedDuties = issue.estimatedDuties().amount();
        }
        this.exchangeRate = issue.exchangeRate();
        this.exchangeRateDate = issue.exchangeRateDate();
        this.validUntil = Objects.requireNonNull(issue.validUntil(), "validUntil");
        this.manual = issue.manual();
        this.pricingSnapshot = issue.pricingSnapshotJson();
        this.status = QuoteStatus.ISSUED;
    }

    public static Quote issue(Issue issue) {
        return new Quote(issue);
    }

    public Money total() {
        return new Money(totalAmount, currency);
    }

    public boolean isExpiredAt(Instant now) {
        return !now.isBefore(validUntil);
    }

    /**
     * Acceptation par le client propriétaire d'un devis émis et non expiré.
     * Un devis expiré passe en EXPIRED et l'acceptation est refusée.
     */
    public void accept(UUID byCustomerId, Instant now) {
        if (customerId != null && !customerId.equals(byCustomerId)) {
            throw new DomainException("Ce devis appartient à un autre client");
        }
        if (status == QuoteStatus.ISSUED && isExpiredAt(now)) {
            status = QuoteStatus.EXPIRED;
            throw new QuoteExpiredException(getId());
        }
        status = LifecycleStatus.transition(status, QuoteStatus.ACCEPTED);
        if (customerId == null) {
            customerId = byCustomerId;
        }
        acceptedAt = now;
    }

    public void expire(Instant now) {
        if (!isExpiredAt(now)) {
            throw new DomainException("Le devis est encore valide");
        }
        status = LifecycleStatus.transition(status, QuoteStatus.EXPIRED);
    }

    public void cancel() {
        status = LifecycleStatus.transition(status, QuoteStatus.CANCELLED);
    }

    /** Données d'émission d'un devis. */
    public record Issue(UUID customerId, UUID tenantId, UUID serviceOfferId, UUID rateCardId,
                        UUID originAddressId, UUID destinationAddressId, int quoteVersion,
                        BigDecimal realWeightKg, BigDecimal volumetricWeightKg, BigDecimal chargeableWeightKg,
                        QuoteAmounts amounts, Money estimatedDuties, BigDecimal exchangeRate,
                        LocalDate exchangeRateDate, Instant validUntil, boolean manual, String pricingSnapshotJson) {
    }
}
