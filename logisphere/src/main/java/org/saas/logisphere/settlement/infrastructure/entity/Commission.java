package org.saas.logisphere.settlement.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.Money;
import org.saas.logisphere.shared.domain.TenantOwned;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/**
 * Commission LogiFlow d'une réservation, calculée avec la règle Odoo en vigueur (référence conservée).
 * Les montants calculés sont immuables ; un remboursement produit un montant ajusté distinct.
 * Exemple : base 200 MAD, taux 10 % -> commission 20 MAD, brut transporteur 180 MAD.
 */
@Entity
@Table(name = "commission", schema = "settlement")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Commission extends AuditableEntity implements TenantOwned {

    @Column(name = "booking_id", nullable = false, unique = true, updatable = false)
    private UUID bookingId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "odoo_rule_ref", nullable = false, length = 50, updatable = false)
    private String odooRuleRef;

    @Column(name = "rate_percent", nullable = false, precision = 5, scale = 2, updatable = false)
    private BigDecimal ratePercent;

    @Column(name = "base_amount", nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal baseAmount;

    @Column(name = "commission_amount", nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal commissionAmount;

    @Column(name = "carrier_gross_amount", nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal carrierGrossAmount;

    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(name = "adjusted_amount", precision = 14, scale = 2)
    private BigDecimal adjustedAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "odoo_sync_status", nullable = false, length = 15)
    private OdooSyncStatus odooSyncStatus;

    private Commission(UUID bookingId, UUID tenantId, String odooRuleRef, BigDecimal ratePercent, Money base) {
        super(Ids.newId());
        if (ratePercent.signum() < 0 || ratePercent.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new DomainException("Taux de commission hors limites : " + ratePercent);
        }
        if (base.isNegative()) {
            throw new DomainException("Base de commission négative");
        }
        this.bookingId = Objects.requireNonNull(bookingId, "bookingId");
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
        this.odooRuleRef = Objects.requireNonNull(odooRuleRef, "odooRuleRef");
        this.ratePercent = ratePercent;
        Money commission = base.percentage(ratePercent);
        this.baseAmount = base.amount();
        this.commissionAmount = commission.amount();
        this.carrierGrossAmount = base.subtract(commission).amount();
        this.currency = base.currency();
        this.odooSyncStatus = OdooSyncStatus.PENDING;
    }

    public static Commission calculate(UUID bookingId, UUID tenantId, String odooRuleRef, BigDecimal ratePercent,
                                       Money base) {
        return new Commission(bookingId, tenantId, odooRuleRef, ratePercent, base);
    }

    public Money commission() {
        return new Money(commissionAmount, currency);
    }

    public Money carrierGross() {
        return new Money(carrierGrossAmount, currency);
    }

    /** Commission effective après remboursements cumulés (au prorata du taux). */
    public Money effectiveCommission() {
        return adjustedAmount == null ? commission() : new Money(adjustedAmount, currency);
    }

    /** Ajuste la commission après un remboursement cumulé de {@code totalRefunded}. */
    public void adjustForRefunds(Money totalRefunded) {
        Money base = new Money(baseAmount, currency);
        if (totalRefunded.isGreaterThan(base)) {
            throw new DomainException("Remboursements supérieurs à la base de commission");
        }
        this.adjustedAmount = base.subtract(totalRefunded).percentage(ratePercent).amount();
        this.odooSyncStatus = OdooSyncStatus.PENDING;
    }

    public void markSyncStatus(OdooSyncStatus status) {
        this.odooSyncStatus = Objects.requireNonNull(status);
    }
}
