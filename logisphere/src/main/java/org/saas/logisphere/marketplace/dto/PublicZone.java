package org.saas.logisphere.marketplace.dto;

/** Zone desservie (ou explicitement exclue, RG-VIS-02) affichée sur la fiche publique. */
public record PublicZone(String name, String countryCode, String region, String city, boolean excluded) {
}
