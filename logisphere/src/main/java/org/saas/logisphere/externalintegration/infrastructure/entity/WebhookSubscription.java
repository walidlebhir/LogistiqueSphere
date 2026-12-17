package org.saas.logisphere.externalintegration.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.BaseEntity;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import org.saas.logisphere.shared.domain.TenantOwned;

/**
 * Abonnement webhook d'un tenant (e-commerce, partenaire). Le secret de signature n'est jamais stocké
 * en clair : seule sa référence dans le coffre de secrets est conservée.
 */
@Entity
@Table(name = "webhook_subscription", schema = "externalintegration")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WebhookSubscription extends AuditableEntity implements TenantOwned {

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "target_url", nullable = false, length = 500)
    private String targetUrl;

    /** Types d'événements souscrits, liste JSON. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "event_types", nullable = false, columnDefinition = "jsonb")
    private String eventTypes;

    @Column(name = "secret_ref", nullable = false, length = 200)
    private String secretRef;

    @Column(name = "active", nullable = false)
    private boolean active;

    private WebhookSubscription(UUID tenantId, String targetUrl, String eventTypesJson, String secretRef) {
        super(Ids.newId());
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
        if (targetUrl == null || !targetUrl.startsWith("https://")) {
            throw new DomainException("Les webhooks exigent une URL HTTPS");
        }
        this.targetUrl = targetUrl;
        this.eventTypes = Objects.requireNonNull(eventTypesJson, "eventTypes");
        this.secretRef = Objects.requireNonNull(secretRef, "secretRef");
        this.active = true;
    }

    public static WebhookSubscription subscribe(UUID tenantId, String targetUrl, String eventTypesJson, String secretRef) {
        return new WebhookSubscription(tenantId, targetUrl, eventTypesJson, secretRef);
    }

    public void rotateSecret(String secretRef) {
        this.secretRef = Objects.requireNonNull(secretRef, "secretRef");
    }

    public void deactivate() {
        this.active = false;
    }
}
