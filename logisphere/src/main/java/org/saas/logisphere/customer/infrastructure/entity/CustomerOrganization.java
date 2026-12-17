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
import org.saas.logisphere.shared.domain.Ids;

import java.util.Objects;
import java.util.UUID;

/** Client professionnel (B2B) regroupant un ou plusieurs clients. */
@Entity
@Table(name = "customer_organization", schema = "customer")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CustomerOrganization extends AuditableEntity {

    @Column(name = "legal_name", nullable = false, length = 200)
    private String legalName;

    /** ICE (Maroc) ou numéro de TVA. */
    @Column(name = "tax_id", length = 50)
    private String taxId;

    @Column(name = "billing_email", length = 255)
    private String billingEmail;

    @Column(name = "billing_address_id")
    private UUID billingAddressId;

    /** Type d'activité : entreprise, e-commerçant, agent import/export, transitaire… */
    @Enumerated(EnumType.STRING)
    @Column(name = "business_type", nullable = false, length = 30)
    private BusinessType businessType;

    private CustomerOrganization(String legalName, String taxId, String billingEmail, BusinessType businessType) {
        super(Ids.newId());
        this.legalName = Objects.requireNonNull(legalName, "legalName");
        this.taxId = taxId;
        this.billingEmail = billingEmail;
        this.businessType = businessType == null ? BusinessType.COMPANY : businessType;
    }

    public static CustomerOrganization create(String legalName, String taxId, String billingEmail) {
        return new CustomerOrganization(legalName, taxId, billingEmail, BusinessType.COMPANY);
    }

    /** Crée l'organisation avec son type d'activité (inscription B2B séparée de celle des transporteurs). */
    public static CustomerOrganization create(String legalName, String taxId, String billingEmail,
                                              BusinessType businessType) {
        return new CustomerOrganization(legalName, taxId, billingEmail, businessType);
    }

    public void changeBusinessType(BusinessType businessType) {
        this.businessType = Objects.requireNonNull(businessType, "businessType");
    }

    /** Raison sociale et identifiant fiscal (ICE / TVA), modifiables par le propriétaire du compte. */
    public void updateLegalDetails(String legalName, String taxId) {
        this.legalName = Objects.requireNonNull(legalName, "legalName");
        this.taxId = taxId;
    }

    public void changeBilling(String billingEmail, UUID billingAddressId) {
        this.billingEmail = billingEmail;
        this.billingAddressId = billingAddressId;
    }
}
