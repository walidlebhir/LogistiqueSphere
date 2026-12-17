package org.saas.logisphere.payment.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.saas.logisphere.shared.domain.BaseEntity;
import org.saas.logisphere.shared.domain.Ids;

import java.time.Instant;
import java.util.Objects;

/**
 * Accusé de réception d'un webhook PSP. La contrainte unique (provider, event_id) garantit qu'un
 * webhook rejoué n'est traité qu'une fois (pas de double paiement ni double remboursement).
 * Seule l'empreinte du contenu est conservée.
 */
@Entity
@Table(name = "payment_webhook_receipt", schema = "payment",
        uniqueConstraints = @UniqueConstraint(name = "uq_webhook_provider_event", columnNames = {"provider", "event_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentWebhookReceipt extends BaseEntity {

    @Column(name = "provider", nullable = false, length = 30, updatable = false)
    private String provider;

    @Column(name = "event_id", nullable = false, length = 100, updatable = false)
    private String eventId;

    @Column(name = "event_type", nullable = false, length = 60, updatable = false)
    private String eventType;

    @Column(name = "payload_sha256", nullable = false, length = 64, updatable = false)
    private String payloadSha256;

    @Column(name = "received_at", nullable = false, updatable = false)
    private Instant receivedAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    private PaymentWebhookReceipt(String provider, String eventId, String eventType, String payloadSha256,
                                  Instant receivedAt) {
        super(Ids.newId());
        this.provider = Objects.requireNonNull(provider, "provider");
        this.eventId = Objects.requireNonNull(eventId, "eventId");
        this.eventType = Objects.requireNonNull(eventType, "eventType");
        this.payloadSha256 = Objects.requireNonNull(payloadSha256, "payloadSha256");
        this.receivedAt = Objects.requireNonNull(receivedAt, "receivedAt");
    }

    public static PaymentWebhookReceipt receive(String provider, String eventId, String eventType,
                                                String payloadSha256, Instant receivedAt) {
        return new PaymentWebhookReceipt(provider, eventId, eventType, payloadSha256, receivedAt);
    }

    public void markProcessed(Instant at) {
        this.processedAt = Objects.requireNonNull(at);
    }
}
