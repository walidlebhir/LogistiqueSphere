package org.saas.logisphere.customer.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record RegisterIndividual(AccountData account, boolean marketingConsent) {
}
