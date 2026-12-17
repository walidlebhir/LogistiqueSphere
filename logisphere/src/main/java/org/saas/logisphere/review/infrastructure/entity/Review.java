package org.saas.logisphere.review.infrastructure.entity;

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
import org.saas.logisphere.shared.domain.LifecycleStatus;

import java.util.Objects;
import java.util.UUID;

/**
 * Avis client vérifié : un seul avis par réservation, déposé après une livraison prouvée
 * (éligibilité vérifiée par le service via le module shipment). Note de 1 à 5.
 */
@Entity
@Table(name = "review", schema = "review")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Review extends AuditableEntity {

    @Column(name = "booking_id", nullable = false, unique = true, updatable = false)
    private UUID bookingId;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private UUID customerId;

    @Column(name = "carrier_id", nullable = false, updatable = false)
    private UUID carrierId;

    @Column(name = "rating", nullable = false, updatable = false)
    private int rating;

    @Column(name = "comment", updatable = false)
    private String comment;

    @Column(name = "carrier_reply")
    private String carrierReply;

    @Enumerated(EnumType.STRING)
    @Column(name = "moderation_status", nullable = false, length = 15)
    private ModerationStatus moderationStatus;

    private Review(UUID bookingId, UUID customerId, UUID carrierId, int rating, String comment) {
        super(Ids.newId());
        if (rating < 1 || rating > 5) {
            throw new DomainException("La note doit être comprise entre 1 et 5");
        }
        this.bookingId = Objects.requireNonNull(bookingId, "bookingId");
        this.customerId = Objects.requireNonNull(customerId, "customerId");
        this.carrierId = Objects.requireNonNull(carrierId, "carrierId");
        this.rating = rating;
        this.comment = comment;
        this.moderationStatus = ModerationStatus.PENDING;
    }

    public static Review submit(UUID bookingId, UUID customerId, UUID carrierId, int rating, String comment) {
        return new Review(bookingId, customerId, carrierId, rating, comment);
    }

    public void approve() {
        moderationStatus = LifecycleStatus.transition(moderationStatus, ModerationStatus.APPROVED);
    }

    public void reject() {
        moderationStatus = LifecycleStatus.transition(moderationStatus, ModerationStatus.REJECTED);
    }

    public void reply(String reply) {
        if (moderationStatus != ModerationStatus.APPROVED) {
            throw new DomainException("Seul un avis publié peut recevoir une réponse");
        }
        this.carrierReply = Objects.requireNonNull(reply, "reply");
    }
}
