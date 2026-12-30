package org.saas.logisphere.marketplace.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import jakarta.persistence.Version;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.IsoCodes;
import org.saas.logisphere.shared.domain.LifecycleStatus;
import org.saas.logisphere.shared.domain.Money;
import org.saas.logisphere.shared.domain.TenantOwned;
import org.saas.logisphere.shared.domain.TransportMode;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/**
 * Offre de service d'un transporteur. Seules les offres PUBLISHED d'un transporteur publié
 * et dont le tenant est actif apparaissent dans la recherche marketplace.
 */
@Entity
@Table(name = "service_offer", schema = "marketplace")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ServiceOffer extends AuditableEntity implements TenantOwned {

    public static final int DEFAULT_SLA_HOURS = 24;
    public static final String DEFAULT_CURRENCY = "MAD";

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "carrier_id", nullable = false, updatable = false)
    private UUID carrierId;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "service_type", nullable = false, length = 20)
    private ServiceType serviceType;

    @Enumerated(EnumType.STRING)
    @Column(name = "transport_mode", nullable = false, length = 10)
    private TransportMode transportMode;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope", nullable = false, length = 15)
    private OfferScope scope;

    @Column(name = "max_weight_kg", precision = 10, scale = 3)
    private BigDecimal maxWeightKg;

    @Column(name = "max_length_cm", precision = 8, scale = 2)
    private BigDecimal maxLengthCm;

    @Column(name = "home_pickup", nullable = false)
    private boolean homePickup;

    @Column(name = "relay_dropoff", nullable = false)
    private boolean relayDropoff;

    @Column(name = "cod_allowed", nullable = false)
    private boolean codAllowed;

    @Column(name = "estimated_days_min")
    private Integer estimatedDaysMin;

    @Column(name = "estimated_days_max")
    private Integer estimatedDaysMax;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private OfferStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "acceptance_mode", nullable = false, length = 10)
    private AcceptanceMode acceptanceMode;

    /** Délai de réponse du transporteur en heures (US-ADM-06 CA2) ; refus automatique à l'échéance. */
    @Column(name = "response_sla_hours", nullable = false)
    private int responseSlaHours;

    /** Plafond du contre-remboursement (RG-B2B-03), dans {@link #currency} ; nul = pas de plafond. */
    @Column(name = "cod_max_amount", precision = 14, scale = 2)
    private BigDecimal codMaxAmount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    /** Motif du dernier refus de validation par LogiFlow (US-LFA-05). */
    @Column(name = "rejection_reason")
    private String rejectionReason;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    private ServiceOffer(UUID tenantId, UUID carrierId, String name, ServiceType serviceType,
                         TransportMode transportMode, OfferScope scope) {
        super(Ids.newId());
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
        this.carrierId = Objects.requireNonNull(carrierId, "carrierId");
        this.name = requireName(name);
        this.serviceType = Objects.requireNonNull(serviceType, "serviceType");
        this.transportMode = Objects.requireNonNull(transportMode, "transportMode");
        this.scope = Objects.requireNonNull(scope, "scope");
        this.status = OfferStatus.DRAFT;
        this.acceptanceMode = AcceptanceMode.MANUAL;
        this.responseSlaHours = DEFAULT_SLA_HOURS;
        this.currency = DEFAULT_CURRENCY;
    }

    public static ServiceOffer draft(UUID tenantId, UUID carrierId, String name, ServiceType serviceType,
                                     TransportMode transportMode, OfferScope scope) {
        return new ServiceOffer(tenantId, carrierId, name, serviceType, transportMode, scope);
    }

    /** Renomme l'offre et change son type, son mode et sa portée (brouillon, suspendue ou publiée). */
    public void rename(String name, ServiceType serviceType, TransportMode transportMode, OfferScope scope) {
        this.name = requireName(name);
        this.serviceType = Objects.requireNonNull(serviceType, "serviceType");
        this.transportMode = Objects.requireNonNull(transportMode, "transportMode");
        this.scope = Objects.requireNonNull(scope, "scope");
    }

    /**
     * Limites physiques. US-COM-03 CA2 : une modification ne vaut que pour les nouveaux devis (les devis et
     * réservations existants ont leur snapshot).
     */
    public void defineLimits(BigDecimal maxWeightKg, BigDecimal maxLengthCm) {
        if ((maxWeightKg != null && maxWeightKg.signum() <= 0) || (maxLengthCm != null && maxLengthCm.signum() <= 0)) {
            throw new DomainException("INVALID_OFFER_LIMITS", "Les limites de poids et de longueur doivent être positives");
        }
        this.maxWeightKg = maxWeightKg;
        this.maxLengthCm = maxLengthCm;
    }

    public void defineOptions(boolean homePickup, boolean relayDropoff, boolean codAllowed) {
        this.homePickup = homePickup;
        this.relayDropoff = relayDropoff;
        this.codAllowed = codAllowed;
        if (!codAllowed) {
            this.codMaxAmount = null;
        }
    }

    /** Plafond COD et devise de l'offre (RG-B2B-03, RG-TR-30). */
    public void defineCashOnDelivery(BigDecimal codMaxAmount, String currency) {
        this.currency = IsoCodes.requireCurrency(currency == null ? DEFAULT_CURRENCY : currency);
        if (codMaxAmount != null) {
            if (!codAllowed) {
                throw new DomainException("COD_NOT_ALLOWED", "Plafond COD sans contre-remboursement autorisé");
            }
            Money cap = new Money(codMaxAmount, this.currency);
            if (cap.isNegative()) {
                throw new DomainException("INVALID_AMOUNT", "Plafond COD négatif");
            }
            this.codMaxAmount = cap.amount();
        } else {
            this.codMaxAmount = null;
        }
    }

    /** Mode d'acceptation et délai de réponse (US-ADM-06). */
    @Column(name = "max_delivery_attempts")
    private Integer maxDeliveryAttempts;

    public void defineDeliveryAttemptLimit(Integer value) {
        if (value != null && value < 1) throw new org.saas.logisphere.shared.domain.DomainException("DELIVERY_ATTEMPT_LIMIT_INVALID", "Limite positive requise");
        maxDeliveryAttempts = value;
    }

    public void defineAcceptance(AcceptanceMode mode, Integer slaHours) {
        this.acceptanceMode = Objects.requireNonNull(mode, "acceptanceMode");
        int hours = slaHours == null ? DEFAULT_SLA_HOURS : slaHours;
        if (hours < 1 || hours > 168) {
            throw new DomainException("INVALID_SLA", "Le délai de réponse doit être compris entre 1 et 168 heures");
        }
        this.responseSlaHours = hours;
    }

    public void defineTransitTime(Integer minDays, Integer maxDays) {
        if ((minDays != null && minDays < 0) || (maxDays != null && maxDays < 0)) {
            throw new DomainException("INVALID_TRANSIT_TIME", "Délai négatif");
        }
        if (minDays != null && maxDays != null && minDays > maxDays) {
            throw new DomainException("INVALID_TRANSIT_TIME", "Délai minimum supérieur au délai maximum");
        }
        this.estimatedDaysMin = minDays;
        this.estimatedDaysMax = maxDays;
    }

    /** DRAFT → PENDING_VALIDATION (US-COM-02 CA2). */
    public void submitForValidation() {
        status = LifecycleStatus.transition(status, OfferStatus.PENDING_VALIDATION);
        rejectionReason = null;
    }

    /** Validation LogiFlow : PENDING_VALIDATION → PUBLISHED ; ou réactivation SUSPENDED → PUBLISHED. */
    public void publish() {
        status = LifecycleStatus.transition(status, OfferStatus.PUBLISHED);
        rejectionReason = null;
    }

    /** Refus de validation par LogiFlow, motif obligatoire : retour en brouillon (US-LFA-05 CA1). */
    public void rejectValidation(String reason) {
        if (status != OfferStatus.PENDING_VALIDATION) {
            throw new org.saas.logisphere.shared.domain.InvalidStateTransitionException(status, OfferStatus.DRAFT);
        }
        if (reason == null || reason.isBlank()) {
            throw new DomainException("REASON_REQUIRED", "Motif de refus obligatoire");
        }
        status = LifecycleStatus.transition(status, OfferStatus.DRAFT);
        rejectionReason = reason.strip();
    }

    /** Suspension immédiate (US-COM-03 CA1) : retirée des résultats, les réservations existantes continuent. */
    public void suspend() {
        status = LifecycleStatus.transition(status, OfferStatus.SUSPENDED);
    }

    public boolean isPublished() {
        return status == OfferStatus.PUBLISHED;
    }

    /** Vérifie les limites physiques de l'offre pour un colis. */
    public boolean accepts(BigDecimal weightKg, BigDecimal longestSideCm) {
        boolean weightOk = maxWeightKg == null || weightKg.compareTo(maxWeightKg) <= 0;
        boolean lengthOk = maxLengthCm == null || longestSideCm == null || longestSideCm.compareTo(maxLengthCm) <= 0;
        return weightOk && lengthOk;
    }

    private static String requireName(String name) {
        if (name == null || name.isBlank()) {
            throw new DomainException("FIELD_REQUIRED", "Nom de l'offre obligatoire");
        }
        String n = name.strip();
        if (n.length() > 150) {
            throw new DomainException("FIELD_TOO_LONG", "Nom de l'offre trop long (150 caractères maximum)");
        }
        return n;
    }
}
