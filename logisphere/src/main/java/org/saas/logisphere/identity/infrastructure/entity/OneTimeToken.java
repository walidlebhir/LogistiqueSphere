package org.saas.logisphere.identity.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.saas.logisphere.shared.domain.AuthenticationFailedException;
import org.saas.logisphere.shared.domain.BaseEntity;
import org.saas.logisphere.shared.domain.Ids;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Jeton à usage unique envoyé par email (activation d'un compte invité, réinitialisation du mot de passe).
 * Seule l'empreinte SHA-256 est stockée ; il expire et ne peut servir qu'une fois.
 */
@Entity
@Table(name = "one_time_token", schema = "identity")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OneTimeToken extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64, updatable = false)
    private String tokenHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "purpose", nullable = false, length = 30, updatable = false)
    private TokenPurpose purpose;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    private OneTimeToken(UUID userId, String tokenHash, TokenPurpose purpose, Instant expiresAt) {
        super(Ids.newId());
        this.userId = Objects.requireNonNull(userId, "userId");
        this.tokenHash = Objects.requireNonNull(tokenHash, "tokenHash");
        this.purpose = Objects.requireNonNull(purpose, "purpose");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
    }

    public static OneTimeToken issue(UUID userId, String tokenHash, TokenPurpose purpose, Instant expiresAt) {
        return new OneTimeToken(userId, tokenHash, purpose, expiresAt);
    }

    /** Consomme le jeton ; refuse un jeton expiré, déjà utilisé ou d'un autre usage. */
    public void consume(TokenPurpose expected, Instant now) {
        if (purpose != expected || usedAt != null || !now.isBefore(expiresAt)) {
            throw new AuthenticationFailedException("Lien invalide ou expiré");
        }
        this.usedAt = now;
    }
}
