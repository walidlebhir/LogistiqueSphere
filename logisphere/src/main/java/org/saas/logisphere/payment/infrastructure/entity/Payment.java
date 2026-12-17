package org.saas.logisphere.payment.infrastructure.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Paiement d'une réservation (une tentative = un paiement). Aucune donnée de carte : seule la référence
 * PSP, unique par prestataire, est conservée. Les remboursements cumulés (en attente + effectués) ne
 * dépassent jamais le montant capturé.
 */
@Entity
@Table(name = "payment", schema = "payment",
        uniqueConstraints = @UniqueConstraint(name = "uq_payment_provider_reference",
                columnNames = {"provider", "psp_reference"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment extends BaseEntity {

    @Column(name = "booking_id", nullable = false, updatable = false)
    private UUID bookingId;

    @Column(name = "provider", nullable = false, length = 30, updatable = false)
    private String provider;

    @Column(name = "psp_reference", length = 100)
    private String pspReference;

    @Enumerated(EnumType.STRING)
    @Column(name = "method", nullable = false, length = 15, updatable = false)
    private PaymentMethod method;

    @Column(name = "amount", nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PaymentStatus status;

    @Column(name = "attempt_number", nullable = false, updatable = false)
    private int attemptNumber;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "authorized_at")
    private Instant authorizedAt;

    @Column(name = "captured_at")
    private Instant capturedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Getter(AccessLevel.NONE)
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @JoinColumn(name = "payment_id", nullable = false, updatable = false)
    @OrderBy("createdAt")
    private List<Refund> refunds = new ArrayList<>();

    private Payment(UUID bookingId, String provider, PaymentMethod method, Money amount, int attemptNumber,
                    Instant now) {
        super(Ids.newId());
        this.bookingId = Objects.requireNonNull(bookingId, "bookingId");
        this.provider = Objects.requireNonNull(provider, "provider");
        this.method = Objects.requireNonNull(method, "method");
        this.amount = amount.amount();
        this.currency = amount.currency();
        this.attemptNumber = attemptNumber;
        this.createdAt = Objects.requireNonNull(now, "now");
        this.status = PaymentStatus.PENDING;
    }

    public static Payment initiate(UUID bookingId, String provider, PaymentMethod method, Money amount,
                                   int attemptNumber, Instant now) {
        Objects.requireNonNull(amount, "amount");
        if (amount.isNegative() || amount.amount().signum() == 0) {
            throw new DomainException("Montant de paiement non positif");
        }
        if (attemptNumber < 1) {
            throw new DomainException("Numéro de tentative invalide");
        }
        return new Payment(bookingId, provider, method, amount, attemptNumber, now);
    }

    /** Le PSP a créé la transaction : sa référence permet de rattacher les webhooks. */
    public void linkPspReference(String pspReference) {
        if (this.pspReference != null && !this.pspReference.equals(pspReference)) {
            throw new DomainException("Référence PSP déjà définie");
        }
        this.pspReference = Objects.requireNonNull(pspReference, "pspReference");
    }

    public void markAuthorized(Instant at) {
        status = LifecycleStatus.transition(status, PaymentStatus.AUTHORIZED);
        authorizedAt = at;
    }

    public void markCaptured(Instant at) {
        status = LifecycleStatus.transition(status, PaymentStatus.CAPTURED);
        capturedAt = at;
    }

    public void markFailed() {
        status = LifecycleStatus.transition(status, PaymentStatus.FAILED);
    }

    public void cancelAuthorization() {
        status = LifecycleStatus.transition(status, PaymentStatus.CANCELLED);
    }

    public void markDisputed() {
        status = LifecycleStatus.transition(status, PaymentStatus.DISPUTED);
    }

    public Refund requestRefund(Money refundAmount, String reason, Instant at) {
        if (status != PaymentStatus.CAPTURED && status != PaymentStatus.PARTIALLY_REFUNDED
                && status != PaymentStatus.DISPUTED) {
            throw new DomainException("Remboursement impossible dans l'état " + status);
        }
        if (refundAmount.isNegative() || refundAmount.amount().signum() == 0) {
            throw new DomainException("Montant de remboursement non positif");
        }
        Money committed = refunds.stream().filter(r -> r.getStatus() != RefundStatus.FAILED).map(Refund::getMoney)
                .reduce(Money.zero(currency), Money::add);
        if (committed.add(refundAmount).isGreaterThan(getMoney())) {
            throw new DomainException("Le remboursement dépasse le montant capturé");
        }
        Refund refund = new Refund(bookingId, refundAmount, reason, at);
        refunds.add(refund);
        return refund;
    }

    /** Confirmation PSP d'un remboursement : met à jour l'état du paiement. */
    public void completeRefund(UUID refundId, String pspReference, Instant at) {
        refund(refundId).complete(pspReference, at);
        PaymentStatus target = refundedAmount().amount().compareTo(amount) == 0
                ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED;
        status = LifecycleStatus.transition(status, target);
    }

    public void failRefund(UUID refundId) {
        refund(refundId).fail();
    }

    public Money refundedAmount() {
        return refunds.stream().filter(r -> r.getStatus() == RefundStatus.COMPLETED).map(Refund::getMoney)
                .reduce(Money.zero(currency), Money::add);
    }

    public Money getMoney() {
        return new Money(amount, currency);
    }

    public List<Refund> getRefunds() {
        return Collections.unmodifiableList(refunds);
    }

    private Refund refund(UUID refundId) {
        return refunds.stream().filter(r -> r.getId().equals(refundId)).findFirst()
                .orElseThrow(() -> new DomainException("Remboursement inconnu : " + refundId));
    }
}
