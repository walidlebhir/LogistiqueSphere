package org.saas.logisphere.customer.dto;

import java.util.List;

/** Droits attribuables à une clé d'API B2B (US-B2B-07 CA1). */
public final class ApiScopes {

    public static final String QUOTES_READ = "quotes:read";
    public static final String BOOKINGS_WRITE = "bookings:write";
    public static final String TRACKING_READ = "tracking:read";

    public static final List<String> ALL = List.of(QUOTES_READ, BOOKINGS_WRITE, TRACKING_READ);

    private ApiScopes() {
    }
}
