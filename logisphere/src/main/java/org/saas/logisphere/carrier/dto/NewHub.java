package org.saas.logisphere.carrier.dto;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record NewHub(String name, String code, Address address, BigDecimal capacityM3) {
}
