package org.saas.logisphere.payment.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UpdateTimestamp;
import org.saas.logisphere.shared.domain.BaseEntity;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.LifecycleStatus;
import org.saas.logisphere.shared.domain.Money;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Remboursement d'un paiement, confirmé par le PSP. Créé uniquement via {@link Payment#requestRefund}. */
@Entity
@Table(name = "refund", schema = "payment")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Refund extends BaseEntity {

    @Column(name = "booking_id", nullable = false, updatable = false)
    private UUID bookingId;

    @Column(name = "amount", nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(name = "reason", length = 50, updatable = false)
    private String reason;

    @Column(name = "psp_reference", unique = true, length = 100)
    private String pspReference;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private RefundStatus status;

    /** Date de la demande de remboursement. */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    Refund(UUID bookingId, Money amount, String reason, Instant requestedAt) {
        super(Ids.newId());
        this.bookingId = Objects.requireNonNull(bookingId, "bookingId");
        Objects.requireNonNull(amount, "amount");
        this.amount = amount.amount();
        this.currency = amount.currency();
        this.reason = reason;
        this.createdAt = Objects.requireNonNull(requestedAt, "requestedAt");
        this.status = RefundStatus.PENDING;
    }

    void complete(String pspReference, Instant at) {
        status = LifecycleStatus.transition(status, RefundStatus.COMPLETED);
        this.pspReference = Objects.requireNonNull(pspReference, "pspReference");
        this.completedAt = at;
    }

    void fail() {
        status = LifecycleStatus.transition(status, RefundStatus.FAILED);
    }

    public Money getMoney() {
        return new Money(amount, currency);
    }
}
