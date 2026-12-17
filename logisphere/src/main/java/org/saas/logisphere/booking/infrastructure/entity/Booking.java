package org.saas.logisphere.booking.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;
import org.saas.logisphere.shared.domain.BaseEntity;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.LifecycleStatus;
import org.saas.logisphere.shared.domain.Money;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Réservation. Propriété partagée : le client ({@code customerId}) et le transporteur ({@code tenantId}).
 * Le devis accepté et la commission sont copiés en snapshot : un changement de tarif ultérieur ne modifie
 * pas la réservation. La création est idempotente par (client, clé d'idempotence).
 */
@Entity
@Table(name = "booking", schema = "booking",
        uniqueConstraints = @UniqueConstraint(name = "uq_booking_customer_idempotency",
                columnNames = {"customer_id", "idempotency_key"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Booking extends BaseEntity {

    private static final String REFERENCE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    @Column(name = "reference", nullable = false, unique = true, length = 20, updatable = false)
    private String reference;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, length = 15)
    private BookingChannel channel;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private UUID customerId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "quote_id", unique = true)
    private UUID quoteId;

    @Column(name = "sender_address_id", nullable = false)
    private UUID senderAddressId;

    @Column(name = "recipient_address_id", nullable = false)
    private UUID recipientAddressId;

    @Enumerated(EnumType.STRING)
    @Column(name = "pickup_mode", nullable = false, length = 15)
    private PickupMode pickupMode;

    @Column(name = "pickup_slot_start")
    private Instant pickupSlotStart;

    @Column(name = "pickup_slot_end")
    private Instant pickupSlotEnd;

    @Column(name = "instructions")
    private String instructions;

    @Column(name = "total_amount", precision = 14, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "currency", length = 3)
    private String currency;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "quote_snapshot", columnDefinition = "jsonb")
    private String quoteSnapshot;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "commission_snapshot", columnDefinition = "jsonb")
    private String commissionSnapshot;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private BookingStatus status;

    @Column(name = "rejection_reason")
    private String rejectionReason;

    @Column(name = "idempotency_key", length = 100, updatable = false)
    private String idempotencyKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    /** Organisation cliente (B2B), pour l'espace pro ; nulle pour un particulier. */
    @Column(name = "organization_id", updatable = false)
    private UUID organizationId;

    /** Demande d'expédition d'origine (module customer), au plus une réservation active par demande. */
    @Column(name = "shipment_request_id", updatable = false)
    private UUID shipmentRequestId;

    @Column(name = "service_offer_id", updatable = false)
    private UUID serviceOfferId;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_mode", length = 15)
    private PaymentMode paymentMode;

    /** Snapshot du colis, du trajet et de l'offre choisie (RG-TR-33) : la réservation ne dépend plus de la source. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "parcel_snapshot", columnDefinition = "jsonb", updatable = false)
    private String parcelSnapshot;

    @Column(name = "cod_amount", precision = 14, scale = 2, updatable = false)
    private BigDecimal codAmount;

    @Column(name = "cod_currency", length = 3, updatable = false)
    private String codCurrency;

    /** Numéro de suivi attribué à la confirmation, repris par l'expédition (module shipment). */
    @Column(name = "tracking_number", length = 30)
    private String trackingNumber;

    /** Échéance de réponse du transporteur (SLA de l'offre) ; refus automatique au-delà (US-ADM-06 CA2). */
    @Column(name = "acceptance_due_at")
    private Instant acceptanceDueAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    /** Nouvelle réservation en brouillon. */
    public static Booking draft(NewBooking request, Instant now) {
        if (request.pickupSlotStart() != null && request.pickupSlotEnd() != null
                && !request.pickupSlotEnd().isAfter(request.pickupSlotStart())) {
            throw new DomainException("Créneau de collecte invalide");
        }
        Booking booking = new Booking(Ids.newId());
        booking.reference = generateReference();
        booking.channel = Objects.requireNonNull(request.channel(), "channel");
        booking.customerId = Objects.requireNonNull(request.customerId(), "customerId");
        booking.tenantId = Objects.requireNonNull(request.tenantId(), "tenantId");
        booking.senderAddressId = Objects.requireNonNull(request.senderAddressId(), "senderAddressId");
        booking.recipientAddressId = Objects.requireNonNull(request.recipientAddressId(), "recipientAddressId");
        booking.pickupMode = Objects.requireNonNull(request.pickupMode(), "pickupMode");
        booking.pickupSlotStart = request.pickupSlotStart();
        booking.pickupSlotEnd = request.pickupSlotEnd();
        booking.instructions = request.instructions();
        booking.idempotencyKey = request.idempotencyKey();
        booking.createdAt = Objects.requireNonNull(now, "now");
        booking.status = BookingStatus.DRAFT;
        return booking;
    }

    private Booking(UUID id) {
        super(id);
    }

    /**
     * Réservation d'une demande d'expédition B2B (spec 03 US-B2B-04) : brouillon rattaché à l'organisation, à la
     * demande d'origine et à l'offre choisie, avec le snapshot du colis et le contre-remboursement à encaisser.
     */
    public static Booking fromShipmentRequest(NewBooking request, ShipmentRequestLink link, Instant now) {
        Booking booking = draft(request, now);
        booking.organizationId = Objects.requireNonNull(link.organizationId(), "organizationId");
        booking.shipmentRequestId = Objects.requireNonNull(link.shipmentRequestId(), "shipmentRequestId");
        booking.serviceOfferId = Objects.requireNonNull(link.serviceOfferId(), "serviceOfferId");
        booking.paymentMode = Objects.requireNonNull(link.paymentMode(), "paymentMode");
        booking.parcelSnapshot = Objects.requireNonNull(link.parcelSnapshotJson(), "parcelSnapshot");
        if (link.cod() != null) {
            if (link.cod().isNegative()) {
                throw new DomainException("INVALID_AMOUNT", "Montant COD négatif");
            }
            booking.codAmount = link.cod().amount();
            booking.codCurrency = link.cod().currency();
        }
        return booking;
    }

    /** Attache le devis accepté et fige ses montants ainsi que la règle de commission. */
    public void attachQuote(UUID quoteId, Money total, String quoteSnapshotJson, String commissionSnapshotJson) {
        if (this.quoteId != null) {
            throw new DomainException("Un devis est déjà attaché à la réservation " + reference);
        }
        status = LifecycleStatus.transition(status, BookingStatus.QUOTED);
        this.quoteId = Objects.requireNonNull(quoteId, "quoteId");
        Objects.requireNonNull(total, "total");
        this.totalAmount = total.amount();
        this.currency = total.currency();
        this.quoteSnapshot = Objects.requireNonNull(quoteSnapshotJson, "quoteSnapshot");
        this.commissionSnapshot = commissionSnapshotJson;
    }

    public void awaitPayment() {
        status = LifecycleStatus.transition(status, BookingStatus.PENDING_PAYMENT);
    }

    /** Paiement autorisé ou capturé par le PSP : la demande part chez le transporteur. */
    public void paymentSecured() {
        status = LifecycleStatus.transition(status, BookingStatus.PENDING_ACCEPTANCE);
    }

    /** Paiement à la livraison : pas de prépaiement, la demande part directement chez le transporteur. */
    public void submitWithoutPrepayment() {
        if (status != BookingStatus.QUOTED) {
            throw new DomainException("Seule une réservation chiffrée peut être soumise sans prépaiement");
        }
        status = LifecycleStatus.transition(status, BookingStatus.PENDING_ACCEPTANCE);
    }

    /**
     * Soumission au transporteur selon le mode de règlement : compte B2B → PENDING_ACCEPTANCE sans prépaiement
     * (US-B2B-06) ; paiement en ligne → PENDING_PAYMENT, le paiement autorisé fera la suite (US-CLI-08).
     *
     * @param responseDueAt échéance de réponse du transporteur (SLA de l'offre)
     */
    public void submit(Instant responseDueAt) {
        if (paymentMode == PaymentMode.ONLINE) {
            awaitPayment();
            return;
        }
        submitWithoutPrepayment();
        acceptanceDueAt = Objects.requireNonNull(responseDueAt, "responseDueAt");
    }

    public void confirm(Instant at) {
        status = LifecycleStatus.transition(status, BookingStatus.CONFIRMED);
        confirmedAt = Objects.requireNonNull(at);
    }

    /** Acceptation (manuelle ou automatique) : CONFIRMED et attribution du numéro de suivi (US-COM-08 CA3). */
    public void confirm(Instant at, String trackingNumber) {
        if (status == BookingStatus.CONFIRMED) {
            // Double clic « Accepter » : 409 plutôt qu'un second événement de confirmation.
            throw new org.saas.logisphere.shared.domain.InvalidStateTransitionException(status, BookingStatus.CONFIRMED);
        }
        confirm(at);
        if (this.trackingNumber == null) {
            this.trackingNumber = Objects.requireNonNull(trackingNumber, "trackingNumber");
        }
        acceptanceDueAt = null;
    }

    /** Vrai si le transporteur n'a pas répondu avant l'échéance. */
    public boolean isAcceptanceOverdue(Instant now) {
        return status == BookingStatus.PENDING_ACCEPTANCE && acceptanceDueAt != null && !now.isBefore(acceptanceDueAt);
    }

    public boolean isFromShipmentRequest() {
        return shipmentRequestId != null;
    }

    public Money getCod() {
        return codAmount == null ? null : new Money(codAmount, codCurrency);
    }

    /** Numéro de suivi lisible « LS » + 12 chiffres (même format que le module shipment). */
    public static String newTrackingNumber() {
        StringBuilder builder = new StringBuilder("LS");
        for (int i = 0; i < 12; i++) {
            builder.append(RANDOM.nextInt(10));
        }
        return builder.toString();
    }

    public void reject(String reason, Instant at) {
        if (reason == null || reason.isBlank()) {
            throw new DomainException("REASON_REQUIRED", "Motif de refus obligatoire");
        }
        status = LifecycleStatus.transition(status, BookingStatus.REJECTED);
        acceptanceDueAt = null;
        rejectionReason = Objects.requireNonNull(reason, "reason");
        cancelledAt = Objects.requireNonNull(at);
    }

    public void cancel(String reason, Instant at) {
        status = LifecycleStatus.transition(status, BookingStatus.CANCELLED);
        acceptanceDueAt = null;
        rejectionReason = reason;
        cancelledAt = Objects.requireNonNull(at);
    }

    /** Montant total figé du devis, nul tant qu'aucun devis n'est attaché. */
    public Money getTotal() {
        return totalAmount == null ? null : new Money(totalAmount, currency);
    }

    public boolean isOwnedByCustomer(UUID customerId) {
        return this.customerId.equals(customerId);
    }

    public boolean isHandledByTenant(UUID tenantId) {
        return this.tenantId.equals(tenantId);
    }

    private static String generateReference() {
        StringBuilder builder = new StringBuilder("BK-");
        for (int i = 0; i < 10; i++) {
            builder.append(REFERENCE_ALPHABET.charAt(RANDOM.nextInt(REFERENCE_ALPHABET.length())));
        }
        return builder.toString();
    }

    /** Lien d'une réservation B2B avec sa demande d'expédition, l'offre choisie et le mode de règlement. */
    public record ShipmentRequestLink(UUID organizationId, UUID shipmentRequestId, UUID serviceOfferId,
                                      PaymentMode paymentMode, String parcelSnapshotJson, Money cod) {
    }

    /** Données de création d'une réservation. */
    public record NewBooking(BookingChannel channel, UUID customerId, UUID tenantId, UUID senderAddressId,
                             UUID recipientAddressId, PickupMode pickupMode, Instant pickupSlotStart,
                             Instant pickupSlotEnd, String instructions, String idempotencyKey) {
    }
}
