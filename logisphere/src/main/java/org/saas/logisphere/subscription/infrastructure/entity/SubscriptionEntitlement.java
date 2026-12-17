package org.saas.logisphere.subscription.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.TenantOwned;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Projection versionnée des droits techniques d'un tenant, synchronisée depuis Odoo.
 * Chaque mise à jour Odoo crée une nouvelle version ; une version plus ancienne reçue en retard est ignorée.
 */
@Entity
@Table(name = "subscription_entitlement", schema = "subscription",
        uniqueConstraints = @UniqueConstraint(name = "uq_entitlement_tenant_version",
                columnNames = {"tenant_id", "entitlement_version"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SubscriptionEntitlement extends AuditableEntity implements TenantOwned {

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "odoo_subscription_ref", length = 50, updatable = false)
    private String odooSubscriptionRef;

    @Column(name = "plan_code", nullable = false, length = 30, updatable = false)
    private String planCode;

    @Column(name = "entitlement_version", nullable = false, updatable = false)
    private int entitlementVersion;

    /** Fonctionnalités activées, ex. {"api": true, "ai_assistant": false}. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "features", nullable = false, columnDefinition = "jsonb", updatable = false)
    private String features;

    /** Quotas, ex. {"users": 10, "vehicles": 5, "shipments_monthly": 500}. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "quotas", nullable = false, columnDefinition = "jsonb", updatable = false)
    private String quotas;

    @Column(name = "valid_from", nullable = false, updatable = false)
    private Instant validFrom;

    @Column(name = "valid_to", updatable = false)
    private Instant validTo;

    @Column(name = "grace_until", updatable = false)
    private Instant graceUntil;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15, updatable = false)
    private EntitlementStatus status;

    @Column(name = "last_synced_at", nullable = false)
    private Instant lastSyncedAt;

    private SubscriptionEntitlement(UUID tenantId, String odooSubscriptionRef, String planCode, int entitlementVersion,
                                    String features, String quotas, Instant validFrom, Instant validTo,
                                    Instant graceUntil, EntitlementStatus status, Instant syncedAt) {
        super(Ids.newId());
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
        this.odooSubscriptionRef = odooSubscriptionRef;
        this.planCode = Objects.requireNonNull(planCode, "planCode");
        this.entitlementVersion = entitlementVersion;
        this.features = Objects.requireNonNull(features, "features");
        this.quotas = Objects.requireNonNull(quotas, "quotas");
        this.validFrom = Objects.requireNonNull(validFrom, "validFrom");
        this.validTo = validTo;
        this.graceUntil = graceUntil;
        this.status = Objects.requireNonNull(status, "status");
        this.lastSyncedAt = Objects.requireNonNull(syncedAt, "syncedAt");
    }

    public static SubscriptionEntitlement fromOdoo(UUID tenantId, String odooSubscriptionRef, String planCode,
                                                   int entitlementVersion, String featuresJson, String quotasJson,
                                                   Instant validFrom, Instant validTo, Instant graceUntil,
                                                   EntitlementStatus status, Instant syncedAt) {
        return new SubscriptionEntitlement(tenantId, odooSubscriptionRef, planCode, entitlementVersion,
                featuresJson, quotasJson, validFrom, validTo, graceUntil, status, syncedAt);
    }

    /** Vrai si cette version doit remplacer la version actuellement appliquée. */
    public boolean supersedes(SubscriptionEntitlement current) {
        return current == null || entitlementVersion > current.entitlementVersion;
    }

    /** Droits utilisables à l'instant donné (essai/actif dans la période, ou impayé encore en délai de grâce). */
    public boolean grantsAccessAt(Instant now) {
        boolean inPeriod = !now.isBefore(validFrom) && (validTo == null || now.isBefore(validTo));
        return switch (status) {
            case TRIAL, ACTIVE -> inPeriod;
            case PAST_DUE -> graceUntil != null && now.isBefore(graceUntil);
            case SUSPENDED, CANCELLED -> false;
        };
    }
}
