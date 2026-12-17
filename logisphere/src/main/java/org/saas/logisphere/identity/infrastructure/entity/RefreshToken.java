package org.saas.logisphere.identity.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.saas.logisphere.shared.domain.BaseEntity;
import org.saas.logisphere.shared.domain.Ids;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Jeton de rafraîchissement (longue durée). Seule son empreinte SHA-256 est stockée.
 * Rotation à chaque usage : l'ancien est révoqué et pointe vers son remplaçant. Réutiliser un jeton
 * déjà révoqué signale un vol : tous les jetons de l'utilisateur sont alors révoqués.
 */
@Entity
@Table(name = "refresh_token", schema = "identity")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RefreshToken extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64, updatable = false)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "replaced_by")
    private UUID replacedBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    private RefreshToken(UUID userId, String tokenHash, Instant expiresAt) {
        super(Ids.newId());
        this.userId = Objects.requireNonNull(userId, "userId");
        this.tokenHash = Objects.requireNonNull(tokenHash, "tokenHash");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
    }

    public static RefreshToken issue(UUID userId, String tokenHash, Instant expiresAt) {
        return new RefreshToken(userId, tokenHash, expiresAt);
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }

    public boolean isExpiredAt(Instant now) {
        return !now.isBefore(expiresAt);
    }

    public void revoke(Instant at, UUID replacedBy) {
        if (revokedAt == null) {
            this.revokedAt = at;
            this.replacedBy = replacedBy;
        }
    }
}
