package org.saas.logisphere.carrier.dto;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record RegisterCarrier(String email, String password, String firstName, String lastName, String phone,
                       String locale, String legalName, String displayName) {
    @Override
    public String toString() {
        return "RegisterCarrier[email=" + email + ", legalName=" + legalName + ", password=***]";
    }
}
