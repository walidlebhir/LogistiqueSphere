package org.saas.logisphere.shipment.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.saas.logisphere.shared.domain.BaseEntity;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.GeoPoint;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.Money;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Preuve de livraison (une par expédition), immuable. Les fichiers (signature, photo)
 * sont dans un stockage objet privé ; seules leurs clés sont conservées.
 */
@Entity
@Table(name = "proof_of_delivery", schema = "shipment")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProofOfDelivery extends BaseEntity {

    @Column(name = "shipment_id", nullable = false, unique = true, updatable = false)
    private UUID shipmentId;

    @Column(name = "mission_id", updatable = false)
    private UUID missionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "method", nullable = false, length = 15, updatable = false)
    private DeliveryMethod method;

    @Column(name = "recipient_name", length = 150, updatable = false)
    private String recipientName;

    @Column(name = "signature_url", updatable = false)
    private String signatureUrl;

    @Column(name = "signature_document_id", updatable = false)
    private UUID signatureDocumentId;

    @Column(name = "location_justification", length = 500, updatable = false)
    private String locationJustification;

    @Column(name = "distance_meters", updatable = false)
    private Double distanceMeters;

    @Column(name = "photo_url", updatable = false)
    private String photoUrl;

    @Column(name = "otp_verified", nullable = false, updatable = false)
    private boolean otpVerified;

    @Column(name = "cod_collected_amount", precision = 14, scale = 2, updatable = false)
    private BigDecimal codCollectedAmount;

    @Column(name = "cod_currency", length = 3, updatable = false)
    private String codCurrency;

    @Column(name = "delivered_at", nullable = false, updatable = false)
    private Instant deliveredAt;

    @Embedded
    private GeoPoint location;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    private ProofOfDelivery(UUID shipmentId, UUID missionId, DeliveryMethod method, String recipientName,
                            String signatureUrl, String photoUrl, boolean otpVerified, Money codCollected,
                            Instant deliveredAt, GeoPoint location) {
        super(Ids.newId());
        this.shipmentId = Objects.requireNonNull(shipmentId, "shipmentId");
        this.missionId = missionId;
        this.method = Objects.requireNonNull(method, "method");
        switch (method) {
            case SIGNATURE -> require(signatureUrl != null, "Signature manquante");
            case PHOTO -> require(photoUrl != null, "Photo manquante");
            case OTP -> require(otpVerified, "Code OTP non vérifié");
        }
        this.recipientName = recipientName;
        this.signatureUrl = signatureUrl;
        this.photoUrl = photoUrl;
        this.otpVerified = otpVerified;
        if (codCollected != null) {
            this.codCollectedAmount = codCollected.amount();
            this.codCurrency = codCollected.currency();
        }
        this.deliveredAt = Objects.requireNonNull(deliveredAt, "deliveredAt");
        this.location = location;
    }

    public static ProofOfDelivery record(UUID shipmentId, UUID missionId, DeliveryMethod method, String recipientName,
                                         String signatureUrl, String photoUrl, boolean otpVerified,
                                         Money codCollected, Instant deliveredAt, GeoPoint location) {
        return new ProofOfDelivery(shipmentId, missionId, method, recipientName, signatureUrl, photoUrl, otpVerified,
                codCollected, deliveredAt, location);
    }

    public static ProofOfDelivery recordPrivateSignature(UUID shipmentId, UUID missionId, String recipientName,
            UUID signatureDocumentId, Instant deliveredAt, GeoPoint location, Double distanceMeters, String justification) {
        require(recipientName != null && !recipientName.isBlank(), "Nom du receptionnaire obligatoire");
        Objects.requireNonNull(signatureDocumentId, "signatureDocumentId");
        var proof = record(shipmentId, missionId, DeliveryMethod.SIGNATURE, recipientName.trim(),
                "private-document:" + signatureDocumentId, null, false, null, deliveredAt, location);
        proof.signatureDocumentId = signatureDocumentId;
        proof.distanceMeters = distanceMeters;
        proof.locationJustification = justification == null ? null : justification.trim();
        return proof;
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new DomainException(message);
        }
    }
}
