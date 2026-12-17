package org.saas.logisphere.settlement.infrastructure.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UpdateTimestamp;
import org.saas.logisphere.shared.domain.BaseEntity;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.LifecycleStatus;
import org.saas.logisphere.shared.domain.Money;
import org.saas.logisphere.shared.domain.TenantOwned;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;

/**
 * Reversement à un transporteur sur une période, dans une seule devise. Les totaux stockés sont
 * recalculés à partir des lignes à chaque ajout ; une réservation n'apparaît qu'une fois.
 */
@Entity
@Table(name = "settlement", schema = "settlement")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Settlement extends BaseEntity implements TenantOwned {

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "period_start", nullable = false, updatable = false)
    private LocalDate periodStart;

    @Column(name = "period_end", nullable = false, updatable = false)
    private LocalDate periodEnd;

    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(name = "gross_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal grossAmount;

    @Column(name = "commission_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal commissionTotal;

    @Column(name = "refunds_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal refundsTotal;

    @Column(name = "net_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal netAmount;

    @Column(name = "psp_payout_reference", unique = true, length = 100)
    private String pspPayoutReference;

    @Column(name = "odoo_ref", length = 50)
    private String odooRef;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private SettlementStatus status;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Getter(AccessLevel.NONE)
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @JoinColumn(name = "settlement_id", nullable = false, updatable = false)
    private List<SettlementLine> lines = new ArrayList<>();

    private Settlement(UUID tenantId, LocalDate periodStart, LocalDate periodEnd, String currency, Instant now) {
        super(Ids.newId());
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
        this.periodStart = Objects.requireNonNull(periodStart, "periodStart");
        this.periodEnd = Objects.requireNonNull(periodEnd, "periodEnd");
        if (periodEnd.isBefore(periodStart)) {
            throw new DomainException("Période de reversement invalide");
        }
        this.currency = Money.zero(currency).currency();
        this.createdAt = Objects.requireNonNull(now, "now");
        this.status = SettlementStatus.PENDING;
        recomputeTotals();
    }

    public static Settlement open(UUID tenantId, LocalDate periodStart, LocalDate periodEnd, String currency,
                                  Instant now) {
        return new Settlement(tenantId, periodStart, periodEnd, currency, now);
    }

    public SettlementLine addLine(UUID bookingId, UUID commissionId, Money gross, Money commission, Money refunds) {
        if (status != SettlementStatus.PENDING && status != SettlementStatus.ON_HOLD) {
            throw new DomainException("Reversement figé dans l'état " + status);
        }
        if (!gross.currency().equals(currency)) {
            throw new DomainException("Devise " + gross.currency() + " différente du reversement " + currency);
        }
        if (lines.stream().anyMatch(l -> l.getBookingId().equals(bookingId))) {
            throw new DomainException("Réservation déjà incluse : " + bookingId);
        }
        SettlementLine line = new SettlementLine(bookingId, commissionId, gross, commission, refunds);
        lines.add(line);
        recomputeTotals();
        return line;
    }

    public void markEligible() {
        if (lines.isEmpty()) {
            throw new DomainException("Reversement vide");
        }
        status = LifecycleStatus.transition(status, SettlementStatus.ELIGIBLE);
    }

    /** Mise en attente (litige, remboursement en cours, délai contractuel). */
    public void hold() {
        status = LifecycleStatus.transition(status, SettlementStatus.ON_HOLD);
    }

    public void startPayout() {
        if (getNet().isNegative()) {
            throw new DomainException("Montant net négatif : aucun versement possible");
        }
        status = LifecycleStatus.transition(status, SettlementStatus.PROCESSING);
    }

    /** Confirmation du versement par le PSP. */
    public void markPaid(String pspPayoutReference, Instant at) {
        status = LifecycleStatus.transition(status, SettlementStatus.PAID);
        this.pspPayoutReference = Objects.requireNonNull(pspPayoutReference, "pspPayoutReference");
        this.paidAt = Objects.requireNonNull(at);
    }

    public void markFailed() {
        status = LifecycleStatus.transition(status, SettlementStatus.FAILED);
    }

    public void reconcile(String odooRef) {
        status = LifecycleStatus.transition(status, SettlementStatus.RECONCILED);
        this.odooRef = Objects.requireNonNull(odooRef, "odooRef");
    }

    public Money getGross() {
        return new Money(grossAmount, currency);
    }

    public Money getCommission() {
        return new Money(commissionTotal, currency);
    }

    public Money getRefunds() {
        return new Money(refundsTotal, currency);
    }

    public Money getNet() {
        return new Money(netAmount, currency);
    }

    public List<SettlementLine> getLines() {
        return Collections.unmodifiableList(lines);
    }

    private void recomputeTotals() {
        grossAmount = sum(SettlementLine::getGrossAmount);
        commissionTotal = sum(SettlementLine::getCommissionAmount);
        refundsTotal = sum(SettlementLine::getRefundsAmount);
        netAmount = new Money(grossAmount, currency).subtract(new Money(commissionTotal, currency))
                .subtract(new Money(refundsTotal, currency)).amount();
    }

    private BigDecimal sum(Function<SettlementLine, BigDecimal> amount) {
        return lines.stream().map(l -> new Money(amount.apply(l), currency))
                .reduce(Money.zero(currency), Money::add).amount();
    }
}
