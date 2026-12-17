package org.saas.logisphere.customer.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.InvalidStateTransitionException;
import org.saas.logisphere.shared.domain.IsoCodes;
import org.saas.logisphere.shared.domain.Money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Demande d'expédition d'une organisation B2B, issue d'un import CSV (US-B2B-04) ou de l'API publique (US-B2B-08).
 * <p>
 * Elle porte tout ce qu'il faut pour réserver (destinataire, colis, valeur, contre-remboursement) et attend que le
 * moteur de réservation la transforme en réservation ({@code READY → BOOKED}). Toutes les demandes appartiennent à
 * l'organisation, quel que soit le membre qui les a créées (RG-B2B-01).
 * Idempotence : la référence commande est unique par organisation (CA5).
 */
@Entity
@Table(name = "shipment_request", schema = "customer")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ShipmentRequest extends AuditableEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "batch_id", updatable = false)
    private UUID batchId;

    @Column(name = "created_by_customer_id", updatable = false)
    private UUID createdByCustomerId;

    /** Clé d'API utilisée (identifiant seulement, jamais la valeur, RG-B2B-05). */
    @Column(name = "api_key_id", updatable = false)
    private UUID apiKeyId;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 10, updatable = false)
    private ImportSource source;

    @Column(name = "order_reference", nullable = false, length = 100, updatable = false)
    private String orderReference;

    @Column(name = "idempotency_key", length = 100, updatable = false)
    private String idempotencyKey;

    @Column(name = "recipient_name", nullable = false, length = 150, updatable = false)
    private String recipientName;

    @Column(name = "recipient_phone", nullable = false, length = 30, updatable = false)
    private String recipientPhone;

    @Column(name = "address_line1", nullable = false, length = 255, updatable = false)
    private String addressLine1;

    @Column(name = "city", nullable = false, length = 100, updatable = false)
    private String city;

    @Column(name = "postal_code", length = 20, updatable = false)
    private String postalCode;

    @Column(name = "country_code", nullable = false, length = 2, updatable = false)
    private String countryCode;

    @Column(name = "weight_kg", nullable = false, precision = 10, scale = 3, updatable = false)
    private BigDecimal weightKg;

    @Column(name = "length_cm", precision = 8, scale = 2, updatable = false)
    private BigDecimal lengthCm;

    @Column(name = "width_cm", precision = 8, scale = 2, updatable = false)
    private BigDecimal widthCm;

    @Column(name = "height_cm", precision = 8, scale = 2, updatable = false)
    private BigDecimal heightCm;

    @Column(name = "contents", nullable = false, length = 255, updatable = false)
    private String contents;

    @Column(name = "declared_value", precision = 14, scale = 2, updatable = false)
    private BigDecimal declaredValue;

    /** Montant à encaisser à la livraison (COD), dans {@link #currency}. */
    @Column(name = "cod_amount", precision = 14, scale = 2, updatable = false)
    private BigDecimal codAmount;

    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "carrier_strategy", nullable = false, length = 20, updatable = false)
    private CarrierStrategy carrierStrategy;

    @Column(name = "carrier_tenant_id", updatable = false)
    private UUID carrierTenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ShipmentRequestStatus status;

    @Column(name = "booking_id")
    private UUID bookingId;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    private ShipmentRequest(Origin origin, Details d) {
        super(Ids.newId());
        this.organizationId = Objects.requireNonNull(origin.organizationId(), "organizationId");
        this.batchId = origin.batchId();
        this.createdByCustomerId = origin.customerId();
        this.apiKeyId = origin.apiKeyId();
        this.source = Objects.requireNonNull(origin.source(), "source");
        this.idempotencyKey = origin.idempotencyKey();
        this.orderReference = requireText(d.orderReference(), "Référence commande");
        this.recipientName = requireText(d.recipientName(), "Nom du destinataire");
        this.recipientPhone = requireText(d.recipientPhone(), "Téléphone du destinataire");
        this.addressLine1 = requireText(d.addressLine1(), "Adresse");
        this.city = requireText(d.city(), "Ville");
        this.postalCode = d.postalCode();
        this.countryCode = IsoCodes.requireCountry(d.countryCode());
        if (d.weightKg() == null || d.weightKg().signum() <= 0) {
            throw new DomainException("INVALID_WEIGHT", "Le poids doit être strictement positif");
        }
        this.weightKg = d.weightKg().setScale(3, RoundingMode.HALF_EVEN);
        this.lengthCm = positiveOrNull(d.lengthCm(), "Longueur");
        this.widthCm = positiveOrNull(d.widthCm(), "Largeur");
        this.heightCm = positiveOrNull(d.heightCm(), "Hauteur");
        this.contents = requireText(d.contents(), "Contenu");
        // RG-TR-30 : montants avec devise ISO 4217, arrondi bancaire (validé par Money).
        this.currency = IsoCodes.requireCurrency(d.currency());
        this.declaredValue = amountOrNull(d.declaredValue(), this.currency);
        this.codAmount = amountOrNull(d.codAmount(), this.currency);
        this.carrierStrategy = Objects.requireNonNull(d.carrierStrategy(), "carrierStrategy");
        if ((carrierStrategy == CarrierStrategy.FIXED_CARRIER) != (d.carrierTenantId() != null)) {
            throw new DomainException("CARRIER_SELECTION_INVALID", "Transporteur imposé incohérent avec la stratégie");
        }
        this.carrierTenantId = d.carrierTenantId();
        this.status = ShipmentRequestStatus.READY;
    }

    public static ShipmentRequest create(Origin origin, Details details) {
        return new ShipmentRequest(origin, details);
    }

    /** Annulation par l'organisation, possible tant que la réservation n'est pas créée (READY → CANCELLED). */
    public void cancel(Instant now) {
        if (status != ShipmentRequestStatus.READY) {
            throw new InvalidStateTransitionException(status, ShipmentRequestStatus.CANCELLED);
        }
        this.status = ShipmentRequestStatus.CANCELLED;
        this.cancelledAt = Objects.requireNonNull(now, "now");
    }

    /** Rattachement à la réservation créée par le moteur de réservation (READY → BOOKED). */
    public void markBooked(UUID bookingId) {
        if (status != ShipmentRequestStatus.READY) {
            throw new InvalidStateTransitionException(status, ShipmentRequestStatus.BOOKED);
        }
        this.bookingId = Objects.requireNonNull(bookingId, "bookingId");
        this.status = ShipmentRequestStatus.BOOKED;
    }

    /**
     * La réservation liée a été refusée par le transporteur ou annulée : la demande redevient READY pour être
     * réservée ailleurs (BOOKED → READY). Sans effet si la demande n'est plus liée à cette réservation (rejeu).
     *
     * @return vrai si la demande a été libérée
     */
    public boolean release(UUID bookingId) {
        if (status != ShipmentRequestStatus.BOOKED || !Objects.equals(this.bookingId, bookingId)) {
            return false;
        }
        this.bookingId = null;
        this.status = ShipmentRequestStatus.READY;
        return true;
    }

    public boolean hasCashOnDelivery() {
        return codAmount != null && codAmount.signum() > 0;
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new DomainException("FIELD_REQUIRED", field + " obligatoire");
        }
        return value.strip();
    }

    private static BigDecimal positiveOrNull(BigDecimal value, String field) {
        if (value == null) {
            return null;
        }
        if (value.signum() <= 0) {
            throw new DomainException("INVALID_DIMENSION", field + " doit être strictement positive");
        }
        return value.setScale(2, RoundingMode.HALF_EVEN);
    }

    private static BigDecimal amountOrNull(BigDecimal value, String currency) {
        if (value == null) {
            return null;
        }
        Money money = new Money(value, currency);
        if (money.isNegative()) {
            throw new DomainException("INVALID_AMOUNT", "Un montant ne peut pas être négatif");
        }
        return money.amount();
    }

    /** Provenance de la demande (lot CSV ou appel API) et clé d'idempotence éventuelle. */
    public record Origin(UUID organizationId, ImportSource source, UUID batchId, UUID customerId, UUID apiKeyId,
                         String idempotencyKey) {
    }

    /** Contenu métier d'une demande, déjà analysé (types Java). */
    public record Details(String orderReference, String recipientName, String recipientPhone, String addressLine1,
                          String city, String postalCode, String countryCode, BigDecimal weightKg,
                          BigDecimal lengthCm, BigDecimal widthCm, BigDecimal heightCm, String contents,
                          BigDecimal declaredValue, BigDecimal codAmount, String currency,
                          CarrierStrategy carrierStrategy, UUID carrierTenantId) {
    }
}
