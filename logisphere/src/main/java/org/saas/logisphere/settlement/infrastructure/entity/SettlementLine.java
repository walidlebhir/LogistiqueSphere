package org.saas.logisphere.settlement.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.saas.logisphere.shared.domain.BaseEntity;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.Money;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Ligne de reversement pour une réservation : net = brut - commission - remboursements.
 * Immuable ; une correction passe par une ligne d'ajustement dans un reversement ultérieur.
 */
@Entity
@Table(name = "settlement_line", schema = "settlement")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SettlementLine extends BaseEntity {

    @Column(name = "booking_id", nullable = false, updatable = false)
    private UUID bookingId;

    @Column(name = "commission_id", updatable = false)
    private UUID commissionId;

    @Column(name = "gross_amount", nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal grossAmount;

    @Column(name = "commission_amount", nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal commissionAmount;

    @Column(name = "refunds_amount", nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal refundsAmount;

    @Column(name = "net_amount", nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal netAmount;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    SettlementLine(UUID bookingId, UUID commissionId, Money gross, Money commission, Money refunds) {
        super(Ids.newId());
        this.bookingId = Objects.requireNonNull(bookingId, "bookingId");
        Objects.requireNonNull(gross, "grossAmount");
        Objects.requireNonNull(commission, "commissionAmount");
        Objects.requireNonNull(refunds, "refundsAmount");
        if (!gross.currency().equals(commission.currency()) || !gross.currency().equals(refunds.currency())) {
            throw new DomainException("Ligne de reversement multi-devises");
        }
        this.commissionId = commissionId;
        this.grossAmount = gross.amount();
        this.commissionAmount = commission.amount();
        this.refundsAmount = refunds.amount();
        this.netAmount = gross.subtract(commission).subtract(refunds).amount();
    }
}
