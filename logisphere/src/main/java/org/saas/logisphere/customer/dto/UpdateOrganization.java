package org.saas.logisphere.customer.dto;

/** Commande de mise à jour de l'organisation ; {@code businessType} et {@code billingAddress} facultatifs. */
public record UpdateOrganization(String legalName, String taxId, String billingEmail, String businessType,
                                 AddressData billingAddress) {

    public UpdateOrganization(String legalName, String taxId, String billingEmail) {
        this(legalName, taxId, billingEmail, null, null);
    }
}
