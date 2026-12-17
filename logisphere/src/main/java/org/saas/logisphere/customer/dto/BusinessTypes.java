package org.saas.logisphere.customer.dto;

import java.util.List;

/** Types d'activité d'une organisation cliente, tels qu'exposés par l'API (alignés sur l'énumération en base). */
public final class BusinessTypes {

    public static final List<String> VALUES = List.of("COMPANY", "ECOMMERCE", "IMPORT_EXPORT_AGENT",
            "FREIGHT_FORWARDER", "INDUSTRIAL", "OTHER");

    /** Expression régulière de validation Jakarta. */
    public static final String PATTERN = "COMPANY|ECOMMERCE|IMPORT_EXPORT_AGENT|FREIGHT_FORWARDER|INDUSTRIAL|OTHER";

    private BusinessTypes() {
    }
}
