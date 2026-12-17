package org.saas.logisphere.review.infrastructure.repository;

import org.saas.logisphere.review.infrastructure.entity.Review;
import org.saas.logisphere.review.infrastructure.entity.ModerationStatus;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ReviewRepository extends JpaRepository<Review, UUID> {

    Optional<Review> findByBookingId(UUID bookingId);

    List<Review> findAllByCarrierIdAndModerationStatus(UUID carrierId, ModerationStatus status);

    /** Avis d'un transporteur dans un statut donné, du plus récent au plus ancien (taille via {@code pageable}). */
    List<Review> findByCarrierIdAndModerationStatusOrderByCreatedAtDesc(UUID carrierId, ModerationStatus status,
                                                                        Pageable pageable);
}
