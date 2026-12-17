package org.saas.logisphere.review.service;

import org.saas.logisphere.marketplace.dto.PublicReview;
import org.saas.logisphere.marketplace.service.PublicReviewsProvider;
import org.saas.logisphere.review.infrastructure.entity.ModerationStatus;
import org.saas.logisphere.review.infrastructure.repository.ReviewRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Avis affichés sur la fiche publique d'un transporteur : uniquement ceux approuvés par la modération,
 * sans l'identité du client ni la réservation (seuls la note, le commentaire, la réponse et la date sortent).
 */
@Component
class ReviewMarketplaceFeed implements PublicReviewsProvider {

    /** Plafond de sécurité : la fiche n'affiche jamais plus de 50 avis d'un coup. */
    private static final int MAX = 50;

    private final ReviewRepository reviews;

    ReviewMarketplaceFeed(ReviewRepository reviews) {
        this.reviews = reviews;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PublicReview> latestApproved(UUID carrierId, int limit) {
        int size = Math.max(1, Math.min(limit, MAX));
        return reviews.findByCarrierIdAndModerationStatusOrderByCreatedAtDesc(carrierId, ModerationStatus.APPROVED,
                        PageRequest.of(0, size)).stream()
                .map(r -> new PublicReview(r.getRating(), r.getComment(), r.getCarrierReply(), r.getCreatedAt()))
                .toList();
    }
}
