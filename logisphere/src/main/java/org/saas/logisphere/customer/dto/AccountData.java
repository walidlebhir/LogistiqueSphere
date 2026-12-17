package org.saas.logisphere.customer.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record AccountData(String email, String password, String firstName, String lastName, String phone, String locale) {
    @Override
    public String toString() {
        return "AccountData[email=" + email + ", password=***]";
    }
}
