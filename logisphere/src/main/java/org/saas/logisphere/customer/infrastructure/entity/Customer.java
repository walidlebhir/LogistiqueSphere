package org.saas.logisphere.customer.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.InvalidStateTransitionException;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Profil client marketplace d'un utilisateur global. Un client peut réserver chez plusieurs transporteurs.
 * Une organisation cliente (B2B) n'est pas un tenant transporteur.
 */
@Entity
@Table(name = "customer", schema = "customer")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Customer extends AuditableEntity {

    @Column(name = "user_id", nullable = false, unique = true, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private CustomerType type;

    @Column(name = "organization_id")
    private UUID organizationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "org_role", length = 20)
    private OrganizationRole orgRole;

    @Column(name = "marketing_consent", nullable = false)
    private boolean marketingConsent;

    /** Appartenance à l'organisation (toujours ACTIVE pour un particulier). */
    @Enumerated(EnumType.STRING)
    @Column(name = "membership_status", nullable = false, length = 20)
    private MembershipStatus membershipStatus;

    @Column(name = "removed_at")
    private Instant removedAt;

    private Customer(UUID userId, CustomerType type, UUID organizationId, OrganizationRole orgRole, boolean marketingConsent) {
        super(Ids.newId());
        this.userId = Objects.requireNonNull(userId, "userId");
        this.type = type;
        this.organizationId = organizationId;
        this.orgRole = orgRole;
        this.marketingConsent = marketingConsent;
        this.membershipStatus = MembershipStatus.ACTIVE;
    }

    public static Customer individual(UUID userId, boolean marketingConsent) {
        return new Customer(userId, CustomerType.INDIVIDUAL, null, null, marketingConsent);
    }

    public static Customer businessMember(UUID userId, UUID organizationId, OrganizationRole role, boolean marketingConsent) {
        return new Customer(userId, CustomerType.BUSINESS,
                Objects.requireNonNull(organizationId, "organizationId"),
                Objects.requireNonNull(role, "orgRole"), marketingConsent);
    }

    /** Propriétaire <b>actif</b> d'une organisation : seul autorisé à gérer membres, facturation et clés d'API. */
    public boolean isOrganizationOwner() {
        return isActiveBusinessMember() && orgRole == OrganizationRole.OWNER;
    }

    /** Membre (OWNER ou MEMBER) d'une organisation B2B qui n'a pas été retiré. */
    public boolean isActiveBusinessMember() {
        return type == CustomerType.BUSINESS && membershipStatus == MembershipStatus.ACTIVE;
    }

    /**
     * Change le rôle d'un membre de l'organisation (US-B2B-02). La règle « au moins un OWNER » (CA3)
     * dépend des autres membres : elle est vérifiée par le service avant l'appel.
     */
    public void changeRole(OrganizationRole role) {
        requireBusiness();
        if (membershipStatus != MembershipStatus.ACTIVE) {
            throw new ConflictException("MEMBER_REMOVED", "Un membre retiré ne peut pas changer de rôle");
        }
        this.orgRole = Objects.requireNonNull(role, "orgRole");
    }

    /** Retire le membre (ACTIVE → REMOVED) : il perd l'accès, ses réservations restent à l'organisation (CA2). */
    public void removeFromOrganization(Instant now) {
        requireBusiness();
        if (membershipStatus == MembershipStatus.REMOVED) {
            throw new InvalidStateTransitionException(MembershipStatus.REMOVED, MembershipStatus.REMOVED);
        }
        this.membershipStatus = MembershipStatus.REMOVED;
        this.removedAt = Objects.requireNonNull(now, "now");
    }

    /** Réintègre un ancien membre réinvité par le propriétaire de la <b>même</b> organisation (REMOVED → ACTIVE, MEMBER). */
    public void reinstate() {
        requireBusiness();
        if (membershipStatus != MembershipStatus.REMOVED) {
            throw new InvalidStateTransitionException(MembershipStatus.ACTIVE, MembershipStatus.ACTIVE);
        }
        this.membershipStatus = MembershipStatus.ACTIVE;
        this.orgRole = OrganizationRole.MEMBER;
        this.removedAt = null;
    }

    private void requireBusiness() {
        if (type != CustomerType.BUSINESS) {
            throw new DomainException("NOT_A_BUSINESS_CUSTOMER", "Opération réservée aux comptes entreprise");
        }
    }

    public void changeMarketingConsent(boolean consent) {
        this.marketingConsent = consent;
    }
}
