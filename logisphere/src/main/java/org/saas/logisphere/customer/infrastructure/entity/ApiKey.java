package org.saas.logisphere.customer.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Clé d'API d'une organisation B2B (US-B2B-07).
 * <ul>
 *   <li>Seule l'empreinte SHA-256 de la clé est stockée ; la valeur n'est affichée qu'une fois, à la création (CA2).</li>
 *   <li>Droits limités ({@code quotes:read}, {@code bookings:write}, {@code tracking:read}), expiration optionnelle,
 *   révocation immédiate (RG-B2B-04).</li>
 *   <li>Limite de débit par minute et compteur d'appels (CA3).</li>
 * </ul>
 */
@Entity
@Table(name = "api_key", schema = "customer")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ApiKey extends AuditableEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "created_by_customer_id", nullable = false, updatable = false)
    private UUID createdByCustomerId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    /** Début lisible de la clé (ex. {@code lsk_3f9a1c2b}), pour la reconnaître dans l'interface. */
    @Column(name = "key_prefix", nullable = false, length = 20, updatable = false)
    private String keyPrefix;

    @Column(name = "key_hash", nullable = false, length = 64, unique = true, updatable = false)
    private String keyHash;

    /** Droits accordés, liste JSON de chaînes. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "scopes", nullable = false, columnDefinition = "jsonb")
    private String scopes;

    @Column(name = "rate_limit_per_minute", nullable = false)
    private int rateLimitPerMinute;

    @Column(name = "expires_at", updatable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    @Column(name = "call_count", nullable = false)
    private long callCount;

    private ApiKey(UUID organizationId, UUID createdByCustomerId, String name, String keyPrefix, String keyHash,
                   String scopesJson, int rateLimitPerMinute, Instant expiresAt, Instant now) {
        super(Ids.newId());
        this.organizationId = Objects.requireNonNull(organizationId, "organizationId");
        this.createdByCustomerId = Objects.requireNonNull(createdByCustomerId, "createdByCustomerId");
        if (name == null || name.isBlank() || name.strip().length() > 100) {
            throw new DomainException("API_KEY_NAME_INVALID", "Nom de clé obligatoire (100 caractères maximum)");
        }
        this.name = name.strip();
        this.keyPrefix = Objects.requireNonNull(keyPrefix, "keyPrefix");
        this.keyHash = Objects.requireNonNull(keyHash, "keyHash");
        this.scopes = Objects.requireNonNull(scopesJson, "scopes");
        if (rateLimitPerMinute < 1 || rateLimitPerMinute > 6000) {
            throw new DomainException("API_KEY_RATE_LIMIT_INVALID", "Limite de débit entre 1 et 6000 appels par minute");
        }
        this.rateLimitPerMinute = rateLimitPerMinute;
        if (expiresAt != null && !expiresAt.isAfter(now)) {
            throw new DomainException("API_KEY_EXPIRY_INVALID", "La date d'expiration doit être dans le futur");
        }
        this.expiresAt = expiresAt;
    }

    public static ApiKey issue(UUID organizationId, UUID createdByCustomerId, String name, String keyPrefix,
                               String keyHash, String scopesJson, int rateLimitPerMinute, Instant expiresAt,
                               Instant now) {
        return new ApiKey(organizationId, createdByCustomerId, name, keyPrefix, keyHash, scopesJson,
                rateLimitPerMinute, expiresAt, now);
    }

    /** Révocation immédiate et définitive (idempotente). */
    public void revoke(Instant now) {
        if (revokedAt == null) {
            this.revokedAt = Objects.requireNonNull(now, "now");
        }
    }

    /** Utilisable : ni révoquée, ni expirée. */
    public boolean isUsableAt(Instant now) {
        return revokedAt == null && (expiresAt == null || expiresAt.isAfter(now));
    }

    /** Statut affiché : ACTIVE, EXPIRED ou REVOKED. */
    public String statusAt(Instant now) {
        if (revokedAt != null) {
            return "REVOKED";
        }
        return expiresAt != null && !expiresAt.isAfter(now) ? "EXPIRED" : "ACTIVE";
    }
}
