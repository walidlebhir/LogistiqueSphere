package org.saas.logisphere.carrier.dto;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record NewAgency(String name, String code, Address address, boolean relayPoint) {
}
