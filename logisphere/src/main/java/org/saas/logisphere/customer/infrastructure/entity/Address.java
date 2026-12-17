package org.saas.logisphere.customer.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.GeoPoint;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.IsoCodes;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Adresse du carnet d'un client ou d'une organisation (expéditeur, destinataire, facturation).
 * Les coordonnées ne sont pas modifiables : les réservations y font référence, une correction
 * crée donc une nouvelle adresse. Seuls le libellé et le statut favori changent.
 */
@Entity
@Table(name = "address", schema = "customer")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Address extends AuditableEntity {

    @Column(name = "customer_id", updatable = false)
    private UUID customerId;

    @Column(name = "organization_id", updatable = false)
    private UUID organizationId;

    @Column(name = "label", length = 100)
    private String label;

    @Column(name = "contact_name", length = 150, updatable = false)
    private String contactName;

    @Column(name = "contact_phone", length = 30, updatable = false)
    private String contactPhone;

    @Column(name = "line1", nullable = false, length = 255, updatable = false)
    private String line1;

    @Column(name = "line2", length = 255, updatable = false)
    private String line2;

    @Column(name = "city", nullable = false, length = 100, updatable = false)
    private String city;

    @Column(name = "region", length = 100, updatable = false)
    private String region;

    @Column(name = "postal_code", length = 20, updatable = false)
    private String postalCode;

    @Column(name = "country_code", nullable = false, length = 2, updatable = false)
    private String countryCode;

    @Embedded
    private GeoPoint location;

    @Column(name = "favorite", nullable = false)
    private boolean favorite;

    /**
     * Clé de déduplication du carnet de destinataires B2B (US-B2B-03 CA2) : empreinte de
     * (nom, téléphone, adresse normalisée). Nulle pour les adresses saisies hors carnet.
     */
    @Column(name = "dedup_key", length = 64, updatable = false)
    private String dedupKey;

    /** Destinataire retiré du carnet : l'adresse reste (réservations), mais n'est plus proposée. */
    @Column(name = "archived_at")
    private Instant archivedAt;

    private Address(UUID customerId, UUID organizationId, Details details) {
        super(Ids.newId());
        if ((customerId == null) == (organizationId == null)) {
            throw new DomainException("Une adresse appartient soit à un client, soit à une organisation");
        }
        this.customerId = customerId;
        this.organizationId = organizationId;
        this.label = details.label();
        this.contactName = details.contactName();
        this.contactPhone = details.contactPhone();
        this.line1 = Objects.requireNonNull(details.line1(), "line1");
        this.line2 = details.line2();
        this.city = Objects.requireNonNull(details.city(), "city");
        this.region = details.region();
        this.postalCode = details.postalCode();
        this.countryCode = IsoCodes.requireCountry(details.countryCode());
        this.location = details.location();
    }

    public static Address ofCustomer(UUID customerId, Details details) {
        return new Address(Objects.requireNonNull(customerId), null, details);
    }

    public static Address ofOrganization(UUID organizationId, Details details) {
        return new Address(null, Objects.requireNonNull(organizationId), details);
    }

    /** Destinataire réutilisable du carnet d'une organisation, avec sa clé de déduplication. */
    public static Address recipientOf(UUID organizationId, Details details, String dedupKey) {
        Address address = new Address(null, Objects.requireNonNull(organizationId), details);
        if (details.contactName() == null || details.contactName().isBlank()
                || details.contactPhone() == null || details.contactPhone().isBlank()) {
            throw new DomainException("RECIPIENT_CONTACT_REQUIRED", "Nom et téléphone du destinataire obligatoires");
        }
        address.dedupKey = Objects.requireNonNull(dedupKey, "dedupKey");
        return address;
    }

    /** Retire le destinataire du carnet (idempotent). */
    public void archive(Instant now) {
        if (archivedAt == null) {
            this.archivedAt = Objects.requireNonNull(now, "now");
        }
    }

    public boolean isArchived() {
        return archivedAt != null;
    }

    public void relabel(String label) {
        this.label = label;
    }

    public void markFavorite(boolean favorite) {
        this.favorite = favorite;
    }

    /** Coordonnées saisies pour créer une adresse. */
    public record Details(String label, String contactName, String contactPhone, String line1, String line2,
                          String city, String region, String postalCode, String countryCode, GeoPoint location) {
    }
}
