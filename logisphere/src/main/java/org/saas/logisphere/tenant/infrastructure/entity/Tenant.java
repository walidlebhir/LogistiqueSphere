package org.saas.logisphere.tenant.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.LifecycleStatus;

import java.time.Instant;
import java.util.Objects;

/**
 * Espace SaaS d'un transporteur. Deux façons de le créer :
 * <ul>
 *   <li>{@link #register} : le transporteur s'inscrit depuis l'application Business ; le tenant attend
 *       la validation d'Odoo (UNDER_REVIEW) puis {@link #approve} le rend ACTIVE ;</li>
 *   <li>{@link #provision} : Odoo crée directement le tenant d'un client déjà validé (idempotent par
 *       {@code provisioningKey}).</li>
 * </ul>
 * Le statut commercial reste dans Odoo ; ce statut-ci est l'éligibilité opérationnelle : une suspension
 * bloque les nouvelles réservations sans abandonner les expéditions en cours.
 */
@Entity
@Table(name = "tenant", schema = "tenant")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Tenant extends AuditableEntity {

    /** Référence du client dans Odoo ; nulle tant que l'inscription n'est pas validée. */
    @Column(name = "odoo_ref", unique = true, length = 50)
    private String odooRef;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TenantStatus status;

    @Column(name = "provisioning_key", unique = true, length = 100)
    private String provisioningKey;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "rejection_reason")
    private String rejectionReason;

    @Embedded
    private TenantSettings settings;

    @Column(name = "activated_at")
    private Instant activatedAt;

    @Column(name = "suspended_at")
    private Instant suspendedAt;

    /** Motif de la dernière suspension décidée dans Odoo (impayé, non-conformité, sanction). */
    @Enumerated(EnumType.STRING)
    @Column(name = "suspension_reason", length = 30)
    private SuspensionReason suspensionReason;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    private Tenant(String name, TenantStatus status) {
        super(Ids.newId());
        this.name = requireName(name);
        this.status = status;
        this.settings = TenantSettings.defaults();
    }

    /** Inscription en libre-service : le tenant attend la validation d'Odoo. */
    public static Tenant register(String name, Instant at) {
        Tenant tenant = new Tenant(name, TenantStatus.UNDER_REVIEW);
        tenant.submittedAt = Objects.requireNonNull(at);
        return tenant;
    }

    /** Provisioning demandé par Odoo pour un client déjà validé : le tenant démarre en PROVISIONING. */
    public static Tenant provision(String odooRef, String name, String provisioningKey) {
        Tenant tenant = new Tenant(name, TenantStatus.PROVISIONING);
        tenant.odooRef = requireOdooRef(odooRef);
        tenant.provisioningKey = Objects.requireNonNull(provisioningKey, "provisioningKey");
        return tenant;
    }

    /**
     * Validation par Odoo d'une inscription : rattache la référence Odoo et active le tenant.
     * Idempotent : une validation rejouée avec la même référence ne change rien.
     */
    public void approve(String odooRef, Instant at) {
        String ref = requireOdooRef(odooRef);
        if (status == TenantStatus.ACTIVE && ref.equals(this.odooRef)) {
            return;
        }
        status = LifecycleStatus.transition(status, TenantStatus.APPROVED);
        this.odooRef = ref;
        this.rejectionReason = null;
        status = LifecycleStatus.transition(status, TenantStatus.PROVISIONING);
        activate(at);
    }

    /** Refus par Odoo : le tenant repasse en brouillon avec le motif, le transporteur peut corriger et resoumettre. */
    public void reject(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new DomainException("Le motif du refus est obligatoire");
        }
        status = LifecycleStatus.transition(status, TenantStatus.DRAFT);
        rejectionReason = reason.strip();
    }

    public void resubmit(Instant at) {
        status = LifecycleStatus.transition(status, TenantStatus.UNDER_REVIEW);
        submittedAt = Objects.requireNonNull(at);
        rejectionReason = null;
    }

    /**
     * Activation (fin du provisioning) ou réactivation après une suspension.
     * Rejouable : sur un tenant déjà ACTIVE, rien ne change (date d'activation d'origine conservée).
     */
    public void activate(Instant at) {
        Objects.requireNonNull(at);
        if (status == TenantStatus.ACTIVE) {
            return;
        }
        status = LifecycleStatus.transition(status, TenantStatus.ACTIVE);
        if (activatedAt == null) {
            activatedAt = at;
        }
        suspendedAt = null;
        suspensionReason = null;
    }

    /** Suspension sans motif précis (compatibilité) : motif {@link SuspensionReason#OTHER}. */
    public void suspend(Instant at) {
        suspend(at, SuspensionReason.OTHER);
    }

    /**
     * Suspension décidée dans Odoo (RG-LFA-05) : plus de nouvelles réservations, aucune donnée supprimée,
     * les expéditions engagées continuent. Rejouable : un tenant déjà suspendu garde sa date de suspension.
     */
    public void suspend(Instant at, SuspensionReason reason) {
        Objects.requireNonNull(at);
        Objects.requireNonNull(reason, "reason");
        if (status == TenantStatus.SUSPENDED) {
            suspensionReason = reason;
            return;
        }
        status = LifecycleStatus.transition(status, TenantStatus.SUSPENDED);
        suspendedAt = at;
        suspensionReason = reason;
    }

    /** Clôture (résiliation) : état final, les données restent conservées. Rejouable. */
    public void close(Instant at) {
        Objects.requireNonNull(at);
        if (status == TenantStatus.CLOSED) {
            return;
        }
        status = LifecycleStatus.transition(status, TenantStatus.CLOSED);
        closedAt = at;
    }

    /** Le nom ne peut changer que tant que l'inscription n'est pas validée ; ensuite il est géré dans Odoo. */
    public void rename(String name) {
        if (odooRef != null) {
            throw new ConflictException("Le nom d'une entreprise validée se modifie dans Odoo");
        }
        this.name = requireName(name);
    }

    public void updateSettings(TenantSettings settings) {
        if (status == TenantStatus.CLOSED) {
            throw new ConflictException("Entreprise clôturée");
        }
        this.settings = Objects.requireNonNull(settings, "settings");
    }

    public boolean isActive() {
        return status == TenantStatus.ACTIVE;
    }

    /** Seul un tenant actif peut recevoir de nouvelles réservations. */
    public boolean acceptsNewBookings() {
        return isActive();
    }

    private static String requireName(String name) {
        if (name == null || name.isBlank() || name.strip().length() > 200) {
            throw new DomainException("Nom d'entreprise invalide");
        }
        return name.strip();
    }

    private static String requireOdooRef(String odooRef) {
        if (odooRef == null || odooRef.isBlank() || odooRef.length() > 50) {
            throw new DomainException("Référence Odoo invalide");
        }
        return odooRef.strip();
    }
}
