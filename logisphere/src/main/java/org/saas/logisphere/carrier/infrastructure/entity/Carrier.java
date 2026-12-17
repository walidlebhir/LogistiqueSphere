package org.saas.logisphere.carrier.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.LifecycleStatus;
import org.saas.logisphere.shared.domain.TenantOwned;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.UUID;

/**
 * Profil public marketplace d'un transporteur (1-1 avec le tenant). Seuls ces champs
 * sont exposés publiquement ; les données opérationnelles restent privées au tenant.
 */
@Entity
@Table(name = "carrier", schema = "carrier")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Carrier extends AuditableEntity implements TenantOwned {

    @Column(name = "tenant_id", nullable = false, unique = true, updatable = false)
    private UUID tenantId;

    @Column(name = "legal_name", nullable = false, length = 200)
    private String legalName;

    @Column(name = "display_name", nullable = false, length = 200)
    private String displayName;

    @Column(name = "logo_url")
    private String logoUrl;

    @Column(name = "description")
    private String description;

    @Column(name = "public_email", length = 255)
    private String publicEmail;

    @Column(name = "public_phone", length = 30)
    private String publicPhone;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "opening_hours", columnDefinition = "jsonb")
    private String openingHours;

    @Column(name = "terms")
    private String terms;

    @Column(name = "rating_avg", precision = 3, scale = 2)
    private BigDecimal ratingAvg;

    @Column(name = "rating_count", nullable = false)
    private int ratingCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "marketplace_status", nullable = false, length = 20)
    private MarketplaceStatus marketplaceStatus;

    private Carrier(UUID tenantId, String legalName, String displayName) {
        super(Ids.newId());
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
        this.legalName = Objects.requireNonNull(legalName, "legalName");
        this.displayName = Objects.requireNonNull(displayName, "displayName");
        this.marketplaceStatus = MarketplaceStatus.HIDDEN;
    }

    public static Carrier create(UUID tenantId, String legalName, String displayName) {
        return new Carrier(tenantId, legalName, displayName);
    }

    public void updateProfile(String displayName, String description, String logoUrl, String publicEmail,
                              String publicPhone, String openingHoursJson, String terms) {
        this.displayName = Objects.requireNonNull(displayName, "displayName");
        this.description = description;
        this.logoUrl = logoUrl;
        this.publicEmail = publicEmail;
        this.publicPhone = publicPhone;
        this.openingHours = openingHoursJson;
        this.terms = terms;
    }

    /** Raison sociale corrigée (ex. inscription refusée puis resoumise). */
    public void changeLegalName(String legalName) {
        this.legalName = Objects.requireNonNull(legalName, "legalName");
    }

    public void submitForValidation() {
        marketplaceStatus = LifecycleStatus.transition(marketplaceStatus, MarketplaceStatus.PENDING_VALIDATION);
    }

    public void publish() {
        marketplaceStatus = LifecycleStatus.transition(marketplaceStatus, MarketplaceStatus.PUBLISHED);
    }

    public void hide() {
        marketplaceStatus = LifecycleStatus.transition(marketplaceStatus, MarketplaceStatus.HIDDEN);
    }

    public void block() {
        marketplaceStatus = LifecycleStatus.transition(marketplaceStatus, MarketplaceStatus.BLOCKED);
    }

    /** Intègre un nouvel avis approuvé dans la moyenne (recalculable depuis le module review). */
    public void recordRating(int rating) {
        if (rating < 1 || rating > 5) {
            throw new DomainException("Note hors limites : " + rating);
        }
        BigDecimal total = (ratingAvg == null ? BigDecimal.ZERO : ratingAvg.multiply(BigDecimal.valueOf(ratingCount)))
                .add(BigDecimal.valueOf(rating));
        ratingCount++;
        ratingAvg = total.divide(BigDecimal.valueOf(ratingCount), 2, RoundingMode.HALF_EVEN);
    }

    public boolean isPublished() {
        return marketplaceStatus == MarketplaceStatus.PUBLISHED;
    }
}
