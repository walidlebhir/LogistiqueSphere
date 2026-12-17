package org.saas.logisphere.marketplace.dto;

import java.time.Instant;

/**
 * Avis client approuvé par la modération, sans identité du client (ni nom, ni réservation).
 *
 * @param carrierReply réponse publique du transporteur, s'il y en a une
 */
public record PublicReview(int rating, String comment, String carrierReply, Instant createdAt) {
}
