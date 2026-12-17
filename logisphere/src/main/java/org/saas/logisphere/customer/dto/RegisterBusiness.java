package org.saas.logisphere.customer.dto;

/**
 * Commande d'inscription d'un client professionnel (B2B) : compte du responsable (futur OWNER) et organisation.
 * Parcours distinct de l'inscription d'un transporteur ({@code POST /api/v1/carriers/register}).
 *
 * @param businessType type d'activité (COMPANY, ECOMMERCE, IMPORT_EXPORT_AGENT, FREIGHT_FORWARDER, INDUSTRIAL,
 *                     OTHER) ; COMPANY si absent
 */
public record RegisterBusiness(AccountData owner, String legalName, String taxId, String billingEmail,
                               AddressData billingAddress, boolean marketingConsent, String businessType) {

    /** Compatibilité : inscription sans type d'activité (COMPANY par défaut). */
    public RegisterBusiness(AccountData owner, String legalName, String taxId, String billingEmail,
                            AddressData billingAddress, boolean marketingConsent) {
        this(owner, legalName, taxId, billingEmail, billingAddress, marketingConsent, null);
    }
}
