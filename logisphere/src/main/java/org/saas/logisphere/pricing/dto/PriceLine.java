package org.saas.logisphere.pricing.dto;

import java.math.BigDecimal;

/**
 * Ligne détaillée d'un devis (US-CLI-05 CA1).
 *
 * @param category BASE, SURCHARGE, OPTION, TAX ou DISCOUNT
 * @param code     FREIGHT, FUEL, REMOTE_AREA, FRAGILE, SATURDAY, INSURANCE, VAT…
 */
public record PriceLine(String category, String code, BigDecimal amount) {
}
